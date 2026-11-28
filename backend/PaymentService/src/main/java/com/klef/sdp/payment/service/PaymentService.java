package com.klef.sdp.payment.service;

import java.util.List;

import com.klef.sdp.payment.dto.PaymentFailureRequest;
import com.klef.sdp.payment.dto.PaymentRequest;
import com.klef.sdp.payment.dto.PaymentResponse;
import com.klef.sdp.payment.dto.RazorpayVerificationRequest;
import com.klef.sdp.payment.dto.RefundRequest;
import com.klef.sdp.payment.dto.RefundResponse;
import com.klef.sdp.payment.dto.WebhookResponse;

public interface PaymentService {

    PaymentResponse create(PaymentRequest request);

    PaymentResponse verifyPayment(RazorpayVerificationRequest request);

    PaymentResponse recordFailure(PaymentFailureRequest request);

    WebhookResponse handleWebhook(String payload, String signature);

    WebhookResponse handleWebhook(String payload, String signature, String eventId);

    PaymentResponse getById(Long paymentId);

    List<PaymentResponse> getByOrderId(Long orderId);

    PaymentResponse getByRazorpayOrderId(String razorpayOrderId);

    List<PaymentResponse> getAllPayments();

    PaymentResponse markSuccess(Long paymentId);

    PaymentResponse markFailed(Long paymentId);

    PaymentResponse refund(Long paymentId);

    RefundResponse refund(Long paymentId, RefundRequest request);

    List<RefundResponse> getRefundsByPaymentId(Long paymentId);

    List<RefundResponse> getRefundsByOrderId(Long orderId);
}
