package com.paymentgateway.service;

import com.paymentgateway.domain.OrderEntity;
import com.paymentgateway.domain.PaymentEntity;
import com.paymentgateway.domain.PaymentStatus;
import com.paymentgateway.exception.ConflictException;
import com.paymentgateway.exception.ResourceNotFoundException;
import com.paymentgateway.repository.OrderRepository;
import com.paymentgateway.repository.PaymentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;

    public OrderService(OrderRepository orderRepository, PaymentRepository paymentRepository) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
    }

    @Transactional
    public OrderEntity createOrder(
            String merchantRef,
            String customerEmail,
            Long amountMinor,
            String currency,
            String description
    ) {
        if (orderRepository.findByMerchantRef(merchantRef).isPresent()) {
            throw new ConflictException("Order already exists for merchantRef: " + merchantRef);
        }
        OrderEntity order = new OrderEntity(
                UUID.randomUUID(),
                merchantRef,
                customerEmail,
                amountMinor,
                currency,
                description
        );
        return orderRepository.save(order);
    }

    @Transactional(readOnly = true)
    public OrderWithPayments getOrder(UUID orderId) {
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        List<PaymentEntity> payments = paymentRepository.findByOrderIdOrderByCreatedAtDesc(orderId);
        return new OrderWithPayments(order, payments);
    }

    @Transactional(readOnly = true)
    public Page<OrderEntity> listOrders(PaymentStatus status, Pageable pageable) {
        if (status != null) {
            return orderRepository.findByStatus(status, pageable);
        }
        return orderRepository.findAll(pageable);
    }

    public record OrderWithPayments(OrderEntity order, List<PaymentEntity> payments) {
    }
}
