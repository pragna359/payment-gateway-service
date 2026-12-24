package com.paymentgateway.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "webhook_events",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_webhook_events_provider_event_id",
                columnNames = {"provider", "event_id"}
        )
)
public class WebhookEventEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 20)
    private PaymentProvider provider;

    @Column(name = "event_id", nullable = false, length = 255)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 120)
    private String eventType;

    @Column(name = "payload", nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(name = "signature_valid", nullable = false)
    private boolean signatureValid;

    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable = false, length = 20)
    private WebhookProcessingStatus processingStatus;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected WebhookEventEntity() {
    }

    public WebhookEventEntity(
            UUID id,
            PaymentProvider provider,
            String eventId,
            String eventType,
            String payload,
            boolean signatureValid
    ) {
        this.id = id;
        this.provider = provider;
        this.eventId = eventId;
        this.eventType = eventType;
        this.payload = payload;
        this.signatureValid = signatureValid;
        this.processingStatus = WebhookProcessingStatus.RECEIVED;
    }

    @PrePersist
    void onCreate() {
        this.receivedAt = Instant.now();
    }

    public void markProcessed() {
        this.processingStatus = WebhookProcessingStatus.PROCESSED;
        this.processedAt = Instant.now();
    }

    public void markIgnored(String reason) {
        this.processingStatus = WebhookProcessingStatus.IGNORED;
        this.errorMessage = reason;
        this.processedAt = Instant.now();
    }

    public void markFailed(String errorMessage) {
        this.processingStatus = WebhookProcessingStatus.FAILED;
        this.errorMessage = errorMessage;
        this.processedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public PaymentProvider getProvider() {
        return provider;
    }

    public String getEventId() {
        return eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public boolean isSignatureValid() {
        return signatureValid;
    }

    public WebhookProcessingStatus getProcessingStatus() {
        return processingStatus;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
