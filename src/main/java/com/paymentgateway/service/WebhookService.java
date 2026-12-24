package com.paymentgateway.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paymentgateway.config.PaymentProperties;
import com.paymentgateway.domain.OrderEntity;
import com.paymentgateway.domain.PaymentEntity;
import com.paymentgateway.domain.PaymentProvider;
import com.paymentgateway.domain.PaymentStatus;
import com.paymentgateway.domain.WebhookEventEntity;
import com.paymentgateway.domain.WebhookProcessingStatus;
import com.paymentgateway.exception.InvalidRequestException;
import com.paymentgateway.exception.InvalidWebhookSignatureException;
import com.paymentgateway.repository.OrderRepository;
import com.paymentgateway.repository.PaymentRepository;
import com.paymentgateway.repository.WebhookEventRepository;
import com.paymentgateway.security.WebhookSignatureVerifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import java.util.UUID;

@Service
public class WebhookService {

    private final WebhookEventRepository webhookEventRepository;
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final WebhookSignatureVerifier signatureVerifier;
    private final PaymentProperties properties;
    private final ObjectMapper objectMapper;

    public WebhookService(
            WebhookEventRepository webhookEventRepository,
            PaymentRepository paymentRepository,
            OrderRepository orderRepository,
            WebhookSignatureVerifier signatureVerifier,
            PaymentProperties properties,
            ObjectMapper objectMapper
    ) {
        this.webhookEventRepository = webhookEventRepository;
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.signatureVerifier = signatureVerifier;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public WebhookProcessResult handleStripeWebhook(String rawPayload, String signatureHeader) {
        boolean valid = signatureVerifier.verifyStripeSignature(
                rawPayload,
                signatureHeader,
                properties.stripe().webhookSecret(),
                properties.stripe().webhookToleranceSeconds()
        );
        if (!valid) {
            throw new InvalidWebhookSignatureException("Invalid Stripe-Signature header");
        }

        JsonNode root = parseJson(rawPayload);
        String eventId = textOrThrow(root, "id", "Missing Stripe event id");
        String eventType = textOrThrow(root, "type", "Missing Stripe event type");

        return processIdempotently(PaymentProvider.STRIPE, eventId, eventType, rawPayload, () -> {
            JsonNode obj = root.path("data").path("object");
            String providerOrderId = obj.path("id").asText(null);
            String providerPaymentId = obj.path("payment_intent").asText(null);
            String metadataPaymentId = obj.path("metadata").path("payment_id").asText(null);

            return switch (eventType) {
                case "checkout.session.completed", "checkout.session.async_payment_succeeded" ->
                        applyOutcome(
                                PaymentProvider.STRIPE,
                                providerOrderId,
                                providerPaymentId,
                                metadataPaymentId,
                                PaymentStatus.PAID,
                                null
                        );
                case "checkout.session.expired", "checkout.session.async_payment_failed" ->
                        applyOutcome(
                                PaymentProvider.STRIPE,
                                providerOrderId,
                                providerPaymentId,
                                metadataPaymentId,
                                PaymentStatus.FAILED,
                                "Stripe event: " + eventType
                        );
                default -> OutcomeResult.ignored("Unhandled Stripe event type: " + eventType);
            };
        });
    }

    @Transactional
    public WebhookProcessResult handleRazorpayWebhook(
            String rawPayload,
            String signatureHeader,
            String eventIdHeader
    ) {
        boolean valid = signatureVerifier.verifyRazorpayWebhookSignature(
                rawPayload,
                signatureHeader,
                properties.razorpay().webhookSecret()
        );
        if (!valid) {
            throw new InvalidWebhookSignatureException("Invalid X-Razorpay-Signature header");
        }

        JsonNode root = parseJson(rawPayload);
        String eventType = textOrThrow(root, "event", "Missing Razorpay event type");
        String eventId = (eventIdHeader != null && !eventIdHeader.isBlank())
                ? eventIdHeader.trim()
                : root.path("id").asText(sha256Hex(rawPayload));

        return processIdempotently(PaymentProvider.RAZORPAY, eventId, eventType, rawPayload, () -> {
            JsonNode paymentNode = root.path("payload").path("payment").path("entity");
            String providerOrderId = paymentNode.path("order_id").asText(null);
            if (providerOrderId == null || providerOrderId.isBlank()) {
                providerOrderId = root.path("payload").path("order").path("entity").path("id").asText(null);
            }
            String providerPaymentId = paymentNode.path("id").asText(null);
            String metadataPaymentId = paymentNode.path("notes").path("payment_id").asText(null);
            String failureReason = paymentNode.path("error_description").asText("Razorpay payment failed");

            return switch (eventType) {
                case "payment.captured", "order.paid" ->
                        applyOutcome(
                                PaymentProvider.RAZORPAY,
                                providerOrderId,
                                providerPaymentId,
                                metadataPaymentId,
                                PaymentStatus.PAID,
                                null
                        );
                case "payment.failed" ->
                        applyOutcome(
                                PaymentProvider.RAZORPAY,
                                providerOrderId,
                                providerPaymentId,
                                metadataPaymentId,
                                PaymentStatus.FAILED,
                                failureReason
                        );
                default -> OutcomeResult.ignored("Unhandled Razorpay event type: " + eventType);
            };
        });
    }

    @Transactional(readOnly = true)
    public Page<WebhookEventEntity> listWebhookEvents(
            PaymentProvider provider,
            WebhookProcessingStatus status,
            Pageable pageable
    ) {
        if (provider != null && status != null) {
            return webhookEventRepository.findByProviderAndProcessingStatus(provider, status, pageable);
        }
        if (provider != null) {
            return webhookEventRepository.findByProvider(provider, pageable);
        }
        if (status != null) {
            return webhookEventRepository.findByProcessingStatus(status, pageable);
        }
        return webhookEventRepository.findAll(pageable);
    }

    private WebhookProcessResult processIdempotently(
            PaymentProvider provider,
            String eventId,
            String eventType,
            String rawPayload,
            OutcomeAction action
    ) {
        Optional<WebhookEventEntity> existing = webhookEventRepository.findByProviderAndEventId(provider, eventId);
        if (existing.isPresent()) {
            WebhookEventEntity event = existing.get();
            return new WebhookProcessResult(
                    event.getId(),
                    eventId,
                    true,
                    event.getProcessingStatus(),
                    "Duplicate webhook event safely ignored"
            );
        }

        WebhookEventEntity event = new WebhookEventEntity(
                UUID.randomUUID(),
                provider,
                eventId,
                eventType,
                rawPayload,
                true
        );

        try {
            event = webhookEventRepository.saveAndFlush(event);
        } catch (DataIntegrityViolationException ex) {
            return new WebhookProcessResult(
                    null,
                    eventId,
                    true,
                    WebhookProcessingStatus.PROCESSED,
                    "Concurrent duplicate webhook event safely ignored"
            );
        }

        try {
            OutcomeResult result = action.execute();
            if (result.ignored()) {
                event.markIgnored(result.message());
            } else {
                event.markProcessed();
            }
            webhookEventRepository.save(event);
            return new WebhookProcessResult(
                    event.getId(),
                    eventId,
                    false,
                    event.getProcessingStatus(),
                    result.message()
            );
        } catch (RuntimeException ex) {
            event.markFailed(ex.getMessage());
            webhookEventRepository.save(event);
            throw ex;
        }
    }

    private OutcomeResult applyOutcome(
            PaymentProvider provider,
            String providerOrderId,
            String providerPaymentId,
            String metadataPaymentId,
            PaymentStatus targetStatus,
            String failureReason
    ) {
        Optional<PaymentEntity> paymentOpt = findPayment(provider, providerOrderId, metadataPaymentId);
        if (paymentOpt.isEmpty()) {
            return OutcomeResult.ignored("No matching payment found for providerOrderId=" + providerOrderId);
        }

        PaymentEntity payment = paymentOpt.get();
        if (payment.getStatus().isTerminal()) {
            return OutcomeResult.ignored("Payment already in terminal state: " + payment.getStatus());
        }

        if (targetStatus == PaymentStatus.PAID) {
            payment.markPaid(providerPaymentId);
        } else if (targetStatus == PaymentStatus.FAILED) {
            payment.markFailed(failureReason, providerPaymentId);
        }
        paymentRepository.save(payment);

        OrderEntity order = payment.getOrder();
        if (!order.getStatus().isTerminal() && order.getStatus().canTransitionTo(targetStatus)) {
            order.transitionTo(targetStatus);
            orderRepository.save(order);
        }

        return OutcomeResult.processed("Updated payment and order to " + targetStatus);
    }

    private Optional<PaymentEntity> findPayment(
            PaymentProvider provider,
            String providerOrderId,
            String metadataPaymentId
    ) {
        if (providerOrderId != null && !providerOrderId.isBlank()) {
            Optional<PaymentEntity> byProviderOrder =
                    paymentRepository.findByProviderAndProviderOrderId(provider, providerOrderId);
            if (byProviderOrder.isPresent()) {
                return byProviderOrder;
            }
        }
        if (metadataPaymentId != null && !metadataPaymentId.isBlank()) {
            try {
                return paymentRepository.findById(UUID.fromString(metadataPaymentId));
            } catch (IllegalArgumentException ignored) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private JsonNode parseJson(String rawPayload) {
        try {
            return objectMapper.readTree(rawPayload);
        } catch (Exception ex) {
            throw new InvalidRequestException("Malformed webhook JSON payload");
        }
    }

    private String textOrThrow(JsonNode node, String field, String errorMessage) {
        JsonNode child = node.get(field);
        if (child == null || child.asText().isBlank()) {
            throw new InvalidRequestException(errorMessage);
        }
        return child.asText();
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    @FunctionalInterface
    private interface OutcomeAction {
        OutcomeResult execute();
    }

    private record OutcomeResult(boolean ignored, String message) {
        static OutcomeResult processed(String message) {
            return new OutcomeResult(false, message);
        }

        static OutcomeResult ignored(String message) {
            return new OutcomeResult(true, message);
        }
    }

    public record WebhookProcessResult(
            UUID webhookEventId,
            String eventId,
            boolean duplicate,
            WebhookProcessingStatus status,
            String message
    ) {
    }
}
