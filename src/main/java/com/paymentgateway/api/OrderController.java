package com.paymentgateway.api;

import com.paymentgateway.api.dto.PaymentDtos.CreateOrderRequest;
import com.paymentgateway.api.dto.PaymentDtos.OrderResponse;
import com.paymentgateway.domain.OrderEntity;
import com.paymentgateway.domain.PaymentStatus;
import com.paymentgateway.service.OrderService;
import com.paymentgateway.service.OrderService.OrderWithPayments;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        OrderEntity order = orderService.createOrder(
                request.merchantRef(),
                request.customerEmail(),
                request.amountMinor(),
                request.currency(),
                request.description()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(OrderResponse.from(order, List.of()));
    }

    @GetMapping("/{orderId}")
    public OrderResponse getOrder(@PathVariable UUID orderId) {
        OrderWithPayments result = orderService.getOrder(orderId);
        return OrderResponse.from(result.order(), result.payments());
    }

    @GetMapping
    public Page<OrderResponse> listOrders(
            @RequestParam(required = false) PaymentStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return orderService.listOrders(status, pageable)
                .map(order -> OrderResponse.from(order, List.of()));
    }
}
