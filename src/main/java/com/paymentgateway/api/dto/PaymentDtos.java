package com.paymentgateway.api.dto;

import com.paymentgateway.domain.OrderEntity;
import com.paymentgateway.domain.PaymentEntity;
import com.paymentgateway.domain.PaymentProvider;
import com.paymentgateway.domain.PaymentStatus;
import com.paymentgateway.domain.WebhookEventEntity;
import com.paymentgateway.domain.WebhookProcessingStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record CreateOrderRequest(
            @NotBlank @Size(max = 100) String merchantRef,
            @NotBlank @Email @Size(max = 255) String customerEmail,
            @NotNull @Positive Long amountMinor,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @Size(max = 500) String description
    ) {
    }

    public record OrderResponse(
            UUID id,
            String merchantRef,
            String customerEmail,
            Long amountMinor,
            String currency,
            PaymentStatus status,
            String description,
            Instant createdAt,
            Instant updatedAt,
            List<PaymentResponse> payments
    ) {
        public static OrderResponse from(OrderEntity order, List<PaymentEntity> payments) {
            return new OrderResponse(
                    order.getId(),
                    order.getMerchantRef(),
                    order.getCustomerEmail(),
                    order.getAmountMinor(),
                    order.getCurrency(),
                    order.getStatus(),
                    order.getDescription(),
                    order.getCreatedAt(),
                    order.getUpdatedAt(),
                    payments.stream().map(PaymentResponse::from).toList()
            );
        }
    }

    public record InitiateCheckoutRequest(
            @NotNull UUID orderId,
            PaymentProvider provider
    ) {
    }

    public record PaymentResponse(
            UUID id,
            UUID orderId,
            PaymentProvider provider,
            String providerOrderId,
            String providerPaymentId,
            String checkoutUrl,
            Long amountMinor,
            String currency,
            PaymentStatus status,
            String failureReason,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static PaymentResponse from(PaymentEntity p) {
            return new PaymentResponse(
                    p.getId(),
                    p.getOrder().getId(),
                    p.getProvider(),
                    p.getProviderOrderId(),
                    p.getProviderPaymentId(),
                    p.getCheckoutUrl(),
                    p.getAmountMinor(),
                    p.getCurrency(),
                    p.getStatus(),
                    p.getFailureReason(),
                    p.getCreatedAt(),
                    p.getUpdatedAt()
            );
        }
    }

    public record RazorpayVerifyRequest(
            @NotBlank String razorpayOrderId,
            @NotBlank String razorpayPaymentId,
            @NotBlank String razorpaySignature
    ) {
    }

    public record WebhookAckResponse(
            UUID webhookEventId,
            String eventId,
            boolean duplicate,
            WebhookProcessingStatus status,
            String message
    ) {
    }

    public record WebhookEventResponse(
            UUID id,
            PaymentProvider provider,
            String eventId,
            String eventType,
            String payload,
            boolean signatureValid,
            WebhookProcessingStatus processingStatus,
            String errorMessage,
            Instant receivedAt,
            Instant processedAt
    ) {
        public static WebhookEventResponse from(WebhookEventEntity e) {
            return new WebhookEventResponse(
                    e.getId(),
                    e.getProvider(),
                    e.getEventId(),
                    e.getEventType(),
                    e.getPayload(),
                    e.isSignatureValid(),
                    e.getProcessingStatus(),
                    e.getErrorMessage(),
                    e.getReceivedAt(),
                    e.getProcessedAt()
            );
        }
    }
}
