package com.paymentgateway.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments")
public class PaymentEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private OrderEntity order;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 20)
    private PaymentProvider provider;

    @Column(name = "provider_order_id", length = 255)
    private String providerOrderId;

    @Column(name = "provider_payment_id", length = 255)
    private String providerPaymentId;

    @Column(name = "checkout_url", length = 1000)
    private String checkoutUrl;

    @Column(name = "amount_minor", nullable = false)
    private Long amountMinor;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentEntity() {
    }

    public PaymentEntity(
            UUID id,
            OrderEntity order,
            PaymentProvider provider,
            Long amountMinor,
            String currency
    ) {
        this.id = id;
        this.order = order;
        this.provider = provider;
        this.amountMinor = amountMinor;
        this.currency = currency.toUpperCase();
        this.status = PaymentStatus.CREATED;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void markPending(String providerOrderId, String checkoutUrl) {
        if (!this.status.canTransitionTo(PaymentStatus.PENDING)) {
            throw new IllegalStateException(
                    "Invalid payment status transition from " + this.status + " to PENDING"
            );
        }
        this.providerOrderId = providerOrderId;
        this.checkoutUrl = checkoutUrl;
        this.status = PaymentStatus.PENDING;
    }

    public void markPaid(String providerPaymentId) {
        if (!this.status.canTransitionTo(PaymentStatus.PAID)) {
            throw new IllegalStateException(
                    "Invalid payment status transition from " + this.status + " to PAID"
            );
        }
        if (providerPaymentId != null && !providerPaymentId.isBlank()) {
            this.providerPaymentId = providerPaymentId;
        }
        this.status = PaymentStatus.PAID;
    }

    public void markFailed(String reason, String providerPaymentId) {
        if (!this.status.canTransitionTo(PaymentStatus.FAILED)) {
            throw new IllegalStateException(
                    "Invalid payment status transition from " + this.status + " to FAILED"
            );
        }
        if (providerPaymentId != null && !providerPaymentId.isBlank()) {
            this.providerPaymentId = providerPaymentId;
        }
        this.failureReason = reason;
        this.status = PaymentStatus.FAILED;
    }

    public UUID getId() {
        return id;
    }

    public OrderEntity getOrder() {
        return order;
    }

    public PaymentProvider getProvider() {
        return provider;
    }

    public String getProviderOrderId() {
        return providerOrderId;
    }

    public String getProviderPaymentId() {
        return providerPaymentId;
    }

    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    public Long getAmountMinor() {
        return amountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
