package com.paymentgateway.repository;

import com.paymentgateway.domain.PaymentProvider;
import com.paymentgateway.domain.WebhookEventEntity;
import com.paymentgateway.domain.WebhookProcessingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface WebhookEventRepository extends JpaRepository<WebhookEventEntity, UUID> {

    Optional<WebhookEventEntity> findByProviderAndEventId(PaymentProvider provider, String eventId);

    Page<WebhookEventEntity> findByProvider(PaymentProvider provider, Pageable pageable);

    Page<WebhookEventEntity> findByProcessingStatus(WebhookProcessingStatus processingStatus, Pageable pageable);

    Page<WebhookEventEntity> findByProviderAndProcessingStatus(
            PaymentProvider provider,
            WebhookProcessingStatus processingStatus,
            Pageable pageable
    );
}
