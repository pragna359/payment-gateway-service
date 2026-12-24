package com.paymentgateway.service;

import com.paymentgateway.config.PaymentProperties;
import com.paymentgateway.domain.OrderEntity;
import com.paymentgateway.domain.PaymentEntity;
import com.paymentgateway.domain.PaymentProvider;
import com.paymentgateway.domain.PaymentStatus;
import com.paymentgateway.exception.ConflictException;
import com.paymentgateway.exception.InvalidRequestException;
import com.paymentgateway.exception.InvalidWebhookSignatureException;
import com.paymentgateway.exception.ResourceNotFoundException;
import com.paymentgateway.provider.PaymentGatewayClient;
import com.paymentgateway.provider.PaymentGatewayClient.ProviderCheckoutResult;
import com.paymentgateway.repository.OrderRepository;
import com.paymentgateway.repository.PaymentRepository;
import com.paymentgateway.security.WebhookSignatureVerifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final List<PaymentGatewayClient> gatewayClients;
    private final WebhookSignatureVerifier signatureVerifier;
    private final PaymentProperties properties;

    public PaymentService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            List<PaymentGatewayClient> gatewayClients,
            WebhookSignatureVerifier signatureVerifier,
            PaymentProperties properties
    ) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.gatewayClients = gatewayClients;
        this.signatureVerifier = signatureVerifier;
        this.properties = properties;
    }

    @Transactional
    public PaymentEntity initiateCheckout(UUID orderId, PaymentProvider requestedProvider) {
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));

        if (order.getStatus() == PaymentStatus.PAID) {
            throw new ConflictException("Order is already PAID: " + orderId);
        }
        if (order.getStatus() == PaymentStatus.FAILED) {
            throw new ConflictException("Order is already FAILED: " + orderId);
        }

        PaymentProvider provider = resolveProvider(order.getCurrency(), requestedProvider);
        PaymentGatewayClient client = gatewayClients.stream()
                .filter(c -> c.provider() == provider)
                .findFirst()
                .orElseThrow(() -> new InvalidRequestException("Unsupported payment provider: " + provider));

        PaymentEntity payment = new PaymentEntity(
                UUID.randomUUID(),
                order,
                provider,
                order.getAmountMinor(),
                order.getCurrency()
        );
        paymentRepository.save(payment);

        if (order.getStatus() == PaymentStatus.CREATED) {
            order.transitionTo(PaymentStatus.PENDING);
        }

        ProviderCheckoutResult result = client.createCheckout(order, payment.getId());
        payment.markPending(result.providerOrderId(), result.checkoutUrl());

        orderRepository.save(order);
        return paymentRepository.save(payment);
    }

    @Transactional(readOnly = true)
    public PaymentEntity getPayment(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
    }

    @Transactional
    public PaymentEntity verifyRazorpayCallback(
            String razorpayOrderId,
            String razorpayPaymentId,
            String razorpaySignature
    ) {
        boolean valid = signatureVerifier.verifyRazorpayPaymentSignature(
                razorpayOrderId,
                razorpayPaymentId,
                razorpaySignature,
                properties.razorpay().keySecret()
        );
        if (!valid) {
            throw new InvalidWebhookSignatureException("Invalid Razorpay payment signature");
        }

        PaymentEntity payment = paymentRepository
                .findByProviderAndProviderOrderId(PaymentProvider.RAZORPAY, razorpayOrderId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Razorpay payment not found for order: " + razorpayOrderId
                ));

        if (payment.getStatus() == PaymentStatus.PAID) {
            return payment;
        }

        payment.markPaid(razorpayPaymentId);
        OrderEntity order = payment.getOrder();
        if (!order.getStatus().isTerminal()) {
            order.transitionTo(PaymentStatus.PAID);
            orderRepository.save(order);
        }
        return paymentRepository.save(payment);
    }

    private PaymentProvider resolveProvider(String currency, PaymentProvider requestedProvider) {
        boolean isInr = "INR".equalsIgnoreCase(currency);
        if (requestedProvider == null) {
            return isInr ? PaymentProvider.RAZORPAY : PaymentProvider.STRIPE;
        }
        if (requestedProvider == PaymentProvider.RAZORPAY && !isInr) {
            throw new InvalidRequestException("Razorpay is only supported for domestic INR orders");
        }
        return requestedProvider;
    }
}
