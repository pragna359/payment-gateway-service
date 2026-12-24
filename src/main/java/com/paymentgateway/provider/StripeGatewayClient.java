package com.paymentgateway.provider;

import com.paymentgateway.config.PaymentProperties;
import com.paymentgateway.domain.OrderEntity;
import com.paymentgateway.domain.PaymentProvider;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.checkout.SessionCreateParams;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class StripeGatewayClient implements PaymentGatewayClient {

    private final PaymentProperties properties;

    public StripeGatewayClient(PaymentProperties properties) {
        this.properties = properties;
    }

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.STRIPE;
    }

    @Override
    public ProviderCheckoutResult createCheckout(OrderEntity order, UUID paymentId) {
        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(properties.stripe().successUrl())
                .setCancelUrl(properties.stripe().cancelUrl())
                .setCustomerEmail(order.getCustomerEmail())
                .setClientReferenceId(order.getId().toString())
                .putMetadata("order_id", order.getId().toString())
                .putMetadata("payment_id", paymentId.toString())
                .putMetadata("merchant_ref", order.getMerchantRef())
                .addLineItem(
                        SessionCreateParams.LineItem.builder()
                                .setQuantity(1L)
                                .setPriceData(
                                        SessionCreateParams.LineItem.PriceData.builder()
                                                .setCurrency(order.getCurrency().toLowerCase())
                                                .setUnitAmount(order.getAmountMinor())
                                                .setProductData(
                                                        SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                                                .setName(order.getDescription() != null
                                                                        ? order.getDescription()
                                                                        : "Order " + order.getMerchantRef())
                                                                .build()
                                                )
                                                .build()
                                )
                                .build()
                )
                .build();

        RequestOptions requestOptions = RequestOptions.builder()
                .setApiKey(properties.stripe().apiKey())
                .build();

        try {
            Session session = Session.create(params, requestOptions);
            return new ProviderCheckoutResult(session.getId(), session.getUrl());
        } catch (StripeException ex) {
            throw new ProviderIntegrationException("Stripe Checkout creation failed: " + ex.getMessage(), ex);
        }
    }
}
