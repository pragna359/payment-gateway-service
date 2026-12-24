package com.paymentgateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paymentgateway.domain.PaymentProvider;
import com.paymentgateway.provider.PaymentGatewayClient.ProviderCheckoutResult;
import com.paymentgateway.provider.RazorpayGatewayClient;
import com.paymentgateway.provider.StripeGatewayClient;
import com.paymentgateway.security.WebhookSignatureVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentLifecycleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private StripeGatewayClient stripeGatewayClient;

    @MockBean
    private RazorpayGatewayClient razorpayGatewayClient;

    @BeforeEach
    void setupMocks() {
        when(stripeGatewayClient.provider()).thenReturn(PaymentProvider.STRIPE);
        when(razorpayGatewayClient.provider()).thenReturn(PaymentProvider.RAZORPAY);
    }

    @Test
    void stripeInternationalFlowAndWebhookIdempotency() throws Exception {
        String merchantRef = "ORD-INTL-" + UUID.randomUUID();
        MvcResult createResult = mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "merchantRef": "%s",
                                  "customerEmail": "intl@example.com",
                                  "amountMinor": 4999,
                                  "currency": "USD",
                                  "description": "Pro Plan"
                                }
                                """.formatted(merchantRef)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn();

        String orderId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText();

        when(stripeGatewayClient.createCheckout(any(), any()))
                .thenReturn(new ProviderCheckoutResult("cs_test_123", "https://checkout.stripe.com/c/pay/cs_test_123"));

        MvcResult checkoutResult = mockMvc.perform(post("/api/v1/payments/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId": "%s"
                                }
                                """.formatted(orderId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider").value("STRIPE"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.providerOrderId").value("cs_test_123"))
                .andReturn();

        String paymentId = objectMapper.readTree(checkoutResult.getResponse().getContentAsString()).get("id").asText();

        String stripePayload = """
                {
                  "id": "evt_stripe_001",
                  "type": "checkout.session.completed",
                  "data": {
                    "object": {
                      "id": "cs_test_123",
                      "payment_intent": "pi_test_999",
                      "metadata": {
                        "payment_id": "%s"
                      }
                    }
                  }
                }
                """.formatted(paymentId);

        // Spoofed webhook with invalid signature must be rejected
        mockMvc.perform(post("/api/v1/webhooks/stripe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Stripe-Signature", "t=" + Instant.now().getEpochSecond() + ",v1=deadbeef")
                        .content(stripePayload))
                .andExpect(status().isUnauthorized());

        long ts = Instant.now().getEpochSecond();
        String validSig = WebhookSignatureVerifier.hmacSha256Hex(ts + "." + stripePayload, "whsec_test_secret_123");
        String sigHeader = "t=" + ts + ",v1=" + validSig;

        // First delivery transitions order & payment to PAID
        mockMvc.perform(post("/api/v1/webhooks/stripe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Stripe-Signature", sigHeader)
                        .content(stripePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.status").value("PROCESSED"));

        // Duplicate delivery is safely ignored
        mockMvc.perform(post("/api/v1/webhooks/stripe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Stripe-Signature", sigHeader)
                        .content(stripePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true));

        mockMvc.perform(get("/api/v1/orders/" + orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.payments[0].status").value("PAID"))
                .andExpect(jsonPath("$.payments[0].providerPaymentId").value("pi_test_999"));

        MvcResult eventsResult = mockMvc.perform(get("/api/v1/webhooks/events?provider=STRIPE"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content = objectMapper.readTree(eventsResult.getResponse().getContentAsString()).get("content");
        assertThat(content).hasSize(1);
    }

    @Test
    void razorpayDomesticFlowCallbackAndFailureWebhook() throws Exception {
        String merchantRef = "ORD-DOM-" + UUID.randomUUID();
        MvcResult createResult = mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "merchantRef": "%s",
                                  "customerEmail": "dom@example.in",
                                  "amountMinor": 150000,
                                  "currency": "INR",
                                  "description": "Domestic Order"
                                }
                                """.formatted(merchantRef)))
                .andExpect(status().isCreated())
                .andReturn();

        String orderId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText();

        when(razorpayGatewayClient.createCheckout(any(), any()))
                .thenReturn(new ProviderCheckoutResult("order_rzp_101", null));

        MvcResult checkoutResult = mockMvc.perform(post("/api/v1/payments/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId": "%s"
                                }
                                """.formatted(orderId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider").value("RAZORPAY"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        String paymentId = objectMapper.readTree(checkoutResult.getResponse().getContentAsString()).get("id").asText();

        String rzpPayload = """
                {
                  "event": "payment.failed",
                  "payload": {
                    "payment": {
                      "entity": {
                        "id": "pay_rzp_fail_1",
                        "order_id": "order_rzp_101",
                        "error_description": "Insufficient funds",
                        "notes": {
                          "payment_id": "%s"
                        }
                      }
                    }
                  }
                }
                """.formatted(paymentId);

        String rzpSig = WebhookSignatureVerifier.hmacSha256Hex(rzpPayload, "rzp_wh_secret_123");

        mockMvc.perform(post("/api/v1/webhooks/razorpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", rzpSig)
                        .header("X-Razorpay-Event-Id", "evt_rzp_fail_001")
                        .content(rzpPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.status").value("PROCESSED"));

        mockMvc.perform(get("/api/v1/payments/" + paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("Insufficient funds"));

        mockMvc.perform(get("/api/v1/orders/" + orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));
    }
}
