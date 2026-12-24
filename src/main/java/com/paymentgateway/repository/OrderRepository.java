package com.paymentgateway.repository;

import com.paymentgateway.domain.OrderEntity;
import com.paymentgateway.domain.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<OrderEntity, UUID> {

    Optional<OrderEntity> findByMerchantRef(String merchantRef);

    Page<OrderEntity> findByStatus(PaymentStatus status, Pageable pageable);
}
