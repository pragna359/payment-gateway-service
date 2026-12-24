package com.paymentgateway.repository;

import com.paymentgateway.domain.PaymentEntity;
import com.paymentgateway.domain.PaymentProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<PaymentEntity, UUID> {

    List<PaymentEntity> findByOrderIdOrderByCreatedAtDesc(UUID orderId);

    Optional<PaymentEntity> findByProviderAndProviderOrderId(PaymentProvider provider, String providerOrderId);

    Optional<PaymentEntity> findByProviderAndProviderPaymentId(PaymentProvider provider, String providerPaymentId);
}
