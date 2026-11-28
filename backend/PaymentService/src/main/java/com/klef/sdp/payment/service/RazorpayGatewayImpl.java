package com.klef.sdp.payment.service;

import java.math.BigDecimal;

import org.json.JSONObject;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.klef.sdp.payment.configuration.RazorpayProperties;
import com.klef.sdp.payment.exception.PaymentGatewayException;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Refund;
import com.razorpay.Utils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class RazorpayGatewayImpl implements RazorpayGateway {

    private final RazorpayProperties properties;

    @Override
    public String createOrder(BigDecimal amount, String currency, String receipt) {
        RazorpayClient client = createClient();
        try {
            long amountInSubunits = amount
                    .multiply(BigDecimal.valueOf(100))
                    .longValueExact();

            JSONObject orderRequest = new JSONObject();
            orderRequest.put("amount", amountInSubunits);
            orderRequest.put("currency", currency);
            orderRequest.put("receipt", receipt);
            orderRequest.put("payment_capture", 1);

            Order order = client.orders.create(orderRequest);
            String razorpayOrderId = order.get("id");
            log.info("Created Razorpay order {} for receipt {}", razorpayOrderId, receipt);
            return razorpayOrderId;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(
                    "Invalid payment amount precision for Razorpay: " + amount, ex);
        } catch (RazorpayException ex) {
            log.error("Failed to create Razorpay order for receipt {}: {}",
                    receipt, ex.getMessage());
            throw new PaymentGatewayException(
                    "Failed to create Razorpay order", ex);
        }
    }

    @Override
    public boolean verifyPaymentSignature(
            String razorpayOrderId,
            String razorpayPaymentId,
            String razorpaySignature) {
        String keySecret = properties.getKey().getSecret();
        if (!StringUtils.hasText(keySecret)) {
            throw new PaymentGatewayException(
                    "Razorpay key secret is not configured");
        }
        try {
            JSONObject options = new JSONObject();
            options.put("razorpay_order_id", razorpayOrderId);
            options.put("razorpay_payment_id", razorpayPaymentId);
            options.put("razorpay_signature", razorpaySignature);
            return Utils.verifyPaymentSignature(options, keySecret);
        } catch (RazorpayException ex) {
            log.warn("Razorpay payment signature verification error for order {}: {}",
                    razorpayOrderId, ex.getMessage());
            return false;
        }
    }

    @Override
    public boolean verifyWebhookSignature(String payload, String signature) {
        String webhookSecret = properties.getWebhook().getSecret();
        if (!StringUtils.hasText(webhookSecret)) {
            throw new PaymentGatewayException(
                    "Razorpay webhook secret is not configured");
        }
        if (!StringUtils.hasText(signature) || !StringUtils.hasText(payload)) {
            return false;
        }
        try {
            return Utils.verifyWebhookSignature(payload, signature, webhookSecret);
        } catch (RazorpayException ex) {
            log.warn("Razorpay webhook signature verification failed: {}",
                    ex.getMessage());
            return false;
        }
    }

    @Override
    public String refundPayment(String razorpayPaymentId, BigDecimal amount) {
        RazorpayClient client = createClient();
        try {
            long amountInSubunits = amount
                    .multiply(BigDecimal.valueOf(100))
                    .longValueExact();

            JSONObject refundRequest = new JSONObject();
            refundRequest.put("amount", amountInSubunits);

            Refund refund = client.payments.refund(razorpayPaymentId, refundRequest);
            String refundId = refund.get("id");
            log.info("Initiated Razorpay refund {} for payment {}",
                    refundId, razorpayPaymentId);
            return refundId;
        } catch (RazorpayException ex) {
            log.error("Failed to refund Razorpay payment {}: {}",
                    razorpayPaymentId, ex.getMessage());
            throw new PaymentGatewayException(
                    "Failed to process Razorpay refund", ex);
        }
    }

    @Override
    public RazorpayPaymentDetails fetchPaymentDetails(String razorpayPaymentId) {
        RazorpayClient client = createClient();
        try {
            com.razorpay.Payment rzpPayment = client.payments.fetch(razorpayPaymentId);
            String orderId = rzpPayment.get("order_id");
            Number amountNum = rzpPayment.get("amount");
            long amountInSubunits = amountNum != null ? amountNum.longValue() : 0L;
            String currency = rzpPayment.get("currency");
            String status = rzpPayment.get("status");
            return new RazorpayPaymentDetails(
                    razorpayPaymentId, orderId, amountInSubunits, currency, status);
        } catch (RazorpayException ex) {
            log.error("Failed to fetch Razorpay payment {}: {}",
                    razorpayPaymentId, ex.getMessage());
            throw new PaymentGatewayException(
                    "Failed to fetch payment details from Razorpay", ex);
        }
    }

    @Override
    public String getKeyId() {
        return properties.getKey().getId();
    }

    private RazorpayClient createClient() {
        String keyId = properties.getKey().getId();
        String keySecret = properties.getKey().getSecret();
        if (!StringUtils.hasText(keyId) || !StringUtils.hasText(keySecret)) {
            throw new PaymentGatewayException(
                    "Razorpay API credentials are not configured");
        }
        try {
            return new RazorpayClient(keyId, keySecret);
        } catch (RazorpayException ex) {
            throw new PaymentGatewayException(
                    "Failed to initialize Razorpay client", ex);
        }
    }
}

