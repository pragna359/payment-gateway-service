package com.paymentgateway.security;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

@Component
public class WebhookSignatureVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private final Clock clock;

    public WebhookSignatureVerifier() {
        this(Clock.systemUTC());
    }

    WebhookSignatureVerifier(Clock clock) {
        this.clock = clock;
    }

    /**
     * Verifies Stripe-Signature header (`t=<unix_ts>,v1=<hmac_hex>`) using constant-time comparison
     * and replay-window tolerance check.
     */
    public boolean verifyStripeSignature(
            String payload,
            String signatureHeader,
            String webhookSecret,
            long toleranceSeconds
    ) {
        if (payload == null || signatureHeader == null || signatureHeader.isBlank()
                || webhookSecret == null || webhookSecret.isBlank()) {
            return false;
        }

        Long timestamp = null;
        List<String> v1Signatures = new ArrayList<>();

        for (String part : signatureHeader.split(",")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            if ("t".equals(kv[0])) {
                try {
                    timestamp = Long.parseLong(kv[1]);
                } catch (NumberFormatException ignored) {
                    return false;
                }
            } else if ("v1".equals(kv[0])) {
                v1Signatures.add(kv[1]);
            }
        }

        if (timestamp == null || v1Signatures.isEmpty()) {
            return false;
        }

        long nowSeconds = clock.instant().getEpochSecond();
        if (toleranceSeconds > 0 && Math.abs(nowSeconds - timestamp) > toleranceSeconds) {
            return false;
        }

        String signedPayload = timestamp + "." + payload;
        String expected = hmacSha256Hex(signedPayload, webhookSecret);
        for (String candidate : v1Signatures) {
            if (constantTimeEquals(expected, candidate)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Verifies Razorpay webhook X-Razorpay-Signature header against the raw request body.
     */
    public boolean verifyRazorpayWebhookSignature(String payload, String signatureHeader, String webhookSecret) {
        if (payload == null || signatureHeader == null || signatureHeader.isBlank()
                || webhookSecret == null || webhookSecret.isBlank()) {
            return false;
        }
        String expected = hmacSha256Hex(payload, webhookSecret);
        return constantTimeEquals(expected, signatureHeader.trim());
    }

    /**
     * Verifies Razorpay checkout callback signature (`razorpay_order_id|razorpay_payment_id`).
     */
    public boolean verifyRazorpayPaymentSignature(
            String razorpayOrderId,
            String razorpayPaymentId,
            String signature,
            String keySecret
    ) {
        if (razorpayOrderId == null || razorpayPaymentId == null || signature == null || keySecret == null) {
            return false;
        }
        String expected = hmacSha256Hex(razorpayOrderId + "|" + razorpayPaymentId, keySecret);
        return constantTimeEquals(expected, signature.trim());
    }

    public static String hmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", ex);
        }
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.toLowerCase().getBytes(StandardCharsets.UTF_8),
                actual.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }
}
