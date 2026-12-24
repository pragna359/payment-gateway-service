package com.paymentgateway.api;

import com.paymentgateway.api.dto.PaymentDtos.WebhookAckResponse;
import com.paymentgateway.api.dto.PaymentDtos.WebhookEventResponse;
import com.paymentgateway.domain.PaymentProvider;
import com.paymentgateway.domain.WebhookProcessingStatus;
import com.paymentgateway.service.WebhookService;
import com.paymentgateway.service.WebhookService.WebhookProcessResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/webhooks")
public class WebhookController {

    private final WebhookService webhookService;

    public WebhookController(WebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping("/stripe")
    public WebhookAckResponse receiveStripeWebhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "Stripe-Signature", required = false) String signatureHeader
    ) {
        WebhookProcessResult result = webhookService.handleStripeWebhook(rawPayload, signatureHeader);
        return toAck(result);
    }

    @PostMapping("/razorpay")
    public WebhookAckResponse receiveRazorpayWebhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signatureHeader,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventIdHeader
    ) {
        WebhookProcessResult result = webhookService.handleRazorpayWebhook(
                rawPayload,
                signatureHeader,
                eventIdHeader
        );
        return toAck(result);
    }

    @GetMapping("/events")
    public Page<WebhookEventResponse> listWebhookEvents(
            @RequestParam(required = false) PaymentProvider provider,
            @RequestParam(required = false) WebhookProcessingStatus status,
            @PageableDefault(size = 20, sort = "receivedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return webhookService.listWebhookEvents(provider, status, pageable)
                .map(WebhookEventResponse::from);
    }

    private static WebhookAckResponse toAck(WebhookProcessResult result) {
        return new WebhookAckResponse(
                result.webhookEventId(),
                result.eventId(),
                result.duplicate(),
                result.status(),
                result.message()
        );
    }
}
