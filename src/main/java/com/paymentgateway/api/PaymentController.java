package com.paymentgateway.api;

import com.paymentgateway.api.dto.PaymentDtos.InitiateCheckoutRequest;
import com.paymentgateway.api.dto.PaymentDtos.PaymentResponse;
import com.paymentgateway.api.dto.PaymentDtos.RazorpayVerifyRequest;
import com.paymentgateway.domain.PaymentEntity;
import com.paymentgateway.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/checkout")
    public ResponseEntity<PaymentResponse> initiateCheckout(
            @Valid @RequestBody InitiateCheckoutRequest request
    ) {
        PaymentEntity payment = paymentService.initiateCheckout(request.orderId(), request.provider());
        return ResponseEntity.status(HttpStatus.CREATED).body(PaymentResponse.from(payment));
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse getPayment(@PathVariable UUID paymentId) {
        return PaymentResponse.from(paymentService.getPayment(paymentId));
    }

    @PostMapping("/razorpay/verify")
    public PaymentResponse verifyRazorpayCallback(@Valid @RequestBody RazorpayVerifyRequest request) {
        PaymentEntity payment = paymentService.verifyRazorpayCallback(
                request.razorpayOrderId(),
                request.razorpayPaymentId(),
                request.razorpaySignature()
        );
        return PaymentResponse.from(payment);
    }
}
