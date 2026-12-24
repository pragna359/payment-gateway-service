package com.paymentgateway.provider;

import com.paymentgateway.config.PaymentProperties;
import com.paymentgateway.domain.OrderEntity;
import com.paymentgateway.domain.PaymentProvider;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import org.json.JSONObject;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class RazorpayGatewayClient implements PaymentGatewayClient {

    private final PaymentProperties properties;

    public RazorpayGatewayClient(PaymentProperties properties) {
        this.properties = properties;
    }

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.RAZORPAY;
    }

    @Override
    public ProviderCheckoutResult createCheckout(OrderEntity order, UUID paymentId) {
        try {
            RazorpayClient client = new RazorpayClient(
                    properties.razorpay().keyId(),
                    properties.razorpay().keySecret()
            );

            JSONObject notes = new JSONObject();
            notes.put("order_id", order.getId().toString());
            notes.put("payment_id", paymentId.toString());
            notes.put("merchant_ref", order.getMerchantRef());

            JSONObject orderRequest = new JSONObject();
            orderRequest.put("amount", order.getAmountMinor());
            orderRequest.put("currency", order.getCurrency().toUpperCase());
            orderRequest.put("receipt", order.getMerchantRef());
            orderRequest.put("notes", notes);

            Order razorpayOrder = client.orders.create(orderRequest);
            String razorpayOrderId = razorpayOrder.get("id");
            return new ProviderCheckoutResult(razorpayOrderId, null);
        } catch (RazorpayException ex) {
            throw new ProviderIntegrationException("Razorpay order creation failed: " + ex.getMessage(), ex);
        }
    }
}
