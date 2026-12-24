package com.paymentgateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "payment")
public record PaymentProperties(
        StripeProperties stripe,
        RazorpayProperties razorpay
) {
    public record StripeProperties(
            String apiKey,
            String webhookSecret,
            String successUrl,
            String cancelUrl,
            long webhookToleranceSeconds
    ) {
    }

    public record RazorpayProperties(
            String keyId,
            String keySecret,
            String webhookSecret
    ) {
    }
}
