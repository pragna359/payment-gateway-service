package com.paymentgateway.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSignatureVerifierTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-24T12:00:00Z");
    private final WebhookSignatureVerifier verifier =
            new WebhookSignatureVerifier(Clock.fixed(FIXED_NOW, ZoneOffset.UTC));

    @Test
    void verifiesValidStripeSignature() {
        String payload = "{\"id\":\"evt_123\",\"type\":\"checkout.session.completed\"}";
        String secret = "whsec_test_secret";
        long ts = FIXED_NOW.getEpochSecond();
        String sig = WebhookSignatureVerifier.hmacSha256Hex(ts + "." + payload, secret);
        String header = "t=" + ts + ",v1=" + sig;

        assertThat(verifier.verifyStripeSignature(payload, header, secret, 300)).isTrue();
    }

    @Test
    void rejectsExpiredOrTamperedStripeSignature() {
        String payload = "{\"id\":\"evt_123\"}";
        String secret = "whsec_test_secret";
        long expiredTs = FIXED_NOW.getEpochSecond() - 600;
        String sig = WebhookSignatureVerifier.hmacSha256Hex(expiredTs + "." + payload, secret);

        assertThat(verifier.verifyStripeSignature(payload, "t=" + expiredTs + ",v1=" + sig, secret, 300))
                .isFalse();

        long validTs = FIXED_NOW.getEpochSecond();
        String validSig = WebhookSignatureVerifier.hmacSha256Hex(validTs + "." + payload, secret);
        assertThat(verifier.verifyStripeSignature("{\"id\":\"evt_tampered\"}", "t=" + validTs + ",v1=" + validSig, secret, 300))
                .isFalse();
    }

    @Test
    void verifiesRazorpayWebhookAndPaymentSignatures() {
        String payload = "{\"event\":\"payment.captured\"}";
        String webhookSecret = "rzp_wh_secret";
        String webhookSig = WebhookSignatureVerifier.hmacSha256Hex(payload, webhookSecret);

        assertThat(verifier.verifyRazorpayWebhookSignature(payload, webhookSig, webhookSecret)).isTrue();
        assertThat(verifier.verifyRazorpayWebhookSignature(payload, "bad_sig", webhookSecret)).isFalse();

        String keySecret = "rzp_key_secret";
        String paymentSig = WebhookSignatureVerifier.hmacSha256Hex("order_abc|pay_xyz", keySecret);
        assertThat(verifier.verifyRazorpayPaymentSignature("order_abc", "pay_xyz", paymentSig, keySecret)).isTrue();
        assertThat(verifier.verifyRazorpayPaymentSignature("order_abc", "pay_other", paymentSig, keySecret)).isFalse();
    }
}
