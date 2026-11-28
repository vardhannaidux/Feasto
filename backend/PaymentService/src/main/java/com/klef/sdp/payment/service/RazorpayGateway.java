package com.klef.sdp.payment.service;

import java.math.BigDecimal;

public interface RazorpayGateway {

    String createOrder(BigDecimal amount, String currency, String receipt);

    boolean verifyPaymentSignature(
            String razorpayOrderId,
            String razorpayPaymentId,
            String razorpaySignature);

    boolean verifyWebhookSignature(String payload, String signature);

    String refundPayment(String razorpayPaymentId, BigDecimal amount);

    RazorpayPaymentDetails fetchPaymentDetails(String razorpayPaymentId);

    String getKeyId();

    record RazorpayPaymentDetails(
            String paymentId,
            String orderId,
            long amountInSubunits,
            String currency,
            String status) {}
}

