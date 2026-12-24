package com.paymentgateway.provider;

import com.paymentgateway.domain.OrderEntity;
import com.paymentgateway.domain.PaymentProvider;

import java.util.UUID;

public interface PaymentGatewayClient {

    PaymentProvider provider();

    ProviderCheckoutResult createCheckout(OrderEntity order, UUID paymentId);

    record ProviderCheckoutResult(
            String providerOrderId,
            String checkoutUrl
    ) {
    }
}
