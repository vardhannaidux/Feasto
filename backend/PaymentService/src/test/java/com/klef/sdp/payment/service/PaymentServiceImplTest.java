package com.klef.sdp.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.klef.sdp.payment.client.OrderClient;
import com.klef.sdp.payment.configuration.RazorpayProperties;
import com.klef.sdp.payment.dto.PaymentFailureRequest;
import com.klef.sdp.payment.dto.PaymentRequest;
import com.klef.sdp.payment.dto.PaymentResponse;
import com.klef.sdp.payment.dto.RazorpayVerificationRequest;
import com.klef.sdp.payment.dto.RefundRequest;
import com.klef.sdp.payment.dto.RefundResponse;
import com.klef.sdp.payment.dto.WebhookResponse;
import com.klef.sdp.payment.entity.Payment;
import com.klef.sdp.payment.entity.PaymentMethod;
import com.klef.sdp.payment.entity.PaymentStatus;
import com.klef.sdp.payment.entity.PaymentWebhookEvent;
import com.klef.sdp.payment.entity.RefundRecord;
import com.klef.sdp.payment.entity.RefundStatus;
import com.klef.sdp.payment.exception.DuplicatePaymentException;
import com.klef.sdp.payment.exception.InvalidPaymentSignatureException;
import com.klef.sdp.payment.exception.InvalidPaymentStateException;
import com.klef.sdp.payment.exception.PaymentNotFoundException;
import com.klef.sdp.payment.repository.PaymentRepository;
import com.klef.sdp.payment.repository.PaymentWebhookEventRepository;
import com.klef.sdp.payment.repository.RefundRepository;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    private static final String INTERNAL_SECRET = "test-internal-secret";

    @Mock
    private PaymentRepository repository;

    @Mock
    private RazorpayGateway razorpayGateway;

    @Mock
    private OrderClient orderClient;

    @Mock
    private PaymentWebhookEventRepository webhookEventRepository;

    @Mock
    private RefundRepository refundRepository;

    private RazorpayProperties razorpayProperties;
    private PaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        razorpayProperties = new RazorpayProperties();
        razorpayProperties.getKey().setId("rzp_test_12345");
        razorpayProperties.setCurrency("INR");

        lenient().when(razorpayGateway.getKeyId()).thenReturn("rzp_test_12345");
        lenient().when(razorpayGateway.createOrder(any(), any(), any()))
                .thenReturn("order_rzp_001");
        lenient().when(webhookEventRepository.save(any(PaymentWebhookEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(refundRepository.save(any(RefundRecord.class)))
                .thenAnswer(invocation -> {
                    RefundRecord r = invocation.getArgument(0);
                    if (r.getRefundRecordId() == null) {
                        r.setRefundRecordId(1L);
                    }
                    return r;
                });

        service = new PaymentServiceImpl(
                repository,
                razorpayGateway,
                razorpayProperties,
                orderClient,
                INTERNAL_SECRET,
                null,
                webhookEventRepository,
                refundRepository);
    }

    @Test
    void createPaymentSuccessfullySavesPaymentAndRazorpayOrder() {
        PaymentRequest request = new PaymentRequest(
                100L,
                BigDecimal.valueOf(250.0),
                PaymentMethod.UPI);

        when(repository.findByOrderId(100L)).thenReturn(List.of());
        when(repository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            payment.setPaymentId(1L);
            return payment;
        });

        PaymentResponse response = service.create(request);

        assertNotNull(response);
        assertEquals(1L, response.getPaymentId());
        assertEquals(100L, response.getOrderId());
        assertEquals(BigDecimal.valueOf(250.0), response.getAmount());
        assertEquals("INR", response.getCurrency());
        assertEquals(PaymentMethod.UPI, response.getPaymentMethod());
        assertEquals(PaymentStatus.PENDING, response.getStatus());
        assertEquals("order_rzp_001", response.getRazorpayOrderId());
        assertEquals("rzp_test_12345", response.getRazorpayKeyId());
        assertNotNull(response.getTransactionReference());

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(repository).save(captor.capture());

        Payment saved = captor.getValue();
        assertEquals("order_rzp_001", saved.getRazorpayOrderId());
        assertTrue(saved.getTransactionReference().startsWith("TXN-"));
        assertNotNull(saved.getCreatedAt());
        assertNotNull(saved.getUpdatedAt());
    }

    @Test
    void createCashOnDeliverySkipsRazorpayOrderCreation() {
        PaymentRequest request = new PaymentRequest(
                101L,
                BigDecimal.valueOf(300.0),
                PaymentMethod.CASH_ON_DELIVERY);

        when(repository.findByOrderId(101L)).thenReturn(List.of());
        when(repository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            payment.setPaymentId(2L);
            return payment;
        });

        PaymentResponse response = service.create(request);

        assertNull(response.getRazorpayOrderId());
        assertEquals(PaymentStatus.PENDING, response.getStatus());
        verify(razorpayGateway, never()).createOrder(any(), any(), any());
    }

    @Test
    void createDuplicatePendingPaymentReturnsExistingIdempotently() {
        Payment existingPending = createPayment(1L, 100L, PaymentStatus.PENDING);
        existingPending.setRazorpayOrderId("order_rzp_existing");

        when(repository.findByOrderId(100L)).thenReturn(List.of(existingPending));

        PaymentRequest request = new PaymentRequest(
                100L,
                BigDecimal.valueOf(250.0),
                PaymentMethod.UPI);

        PaymentResponse response = service.create(request);

        assertEquals(1L, response.getPaymentId());
        assertEquals("order_rzp_existing", response.getRazorpayOrderId());
        verify(razorpayGateway, never()).createOrder(any(), any(), any());
        verify(repository, never()).save(any());
    }

    @Test
    void createThrowsDuplicateExceptionWhenOrderAlreadyPaid() {
        Payment existingSuccess = createPayment(1L, 100L, PaymentStatus.SUCCESS);
        when(repository.findByOrderId(100L)).thenReturn(List.of(existingSuccess));

        PaymentRequest request = new PaymentRequest(
                100L,
                BigDecimal.valueOf(250.0),
                PaymentMethod.UPI);

        assertThrows(DuplicatePaymentException.class, () -> service.create(request));
        verify(razorpayGateway, never()).createOrder(any(), any(), any());
    }

    @Test
    void verifyPaymentSuccessMarksPaidAndNotifiesOrderService() {
        Payment pending = createPayment(1L, 100L, PaymentStatus.PENDING);
        pending.setRazorpayOrderId("order_rzp_123");

        when(repository.findWithLockByRazorpayOrderId("order_rzp_123"))
                .thenReturn(Optional.of(pending));
        when(razorpayGateway.verifyPaymentSignature(
                "order_rzp_123", "pay_rzp_456", "sig_valid"))
                .thenReturn(true);
        when(razorpayGateway.fetchPaymentDetails("pay_rzp_456"))
                .thenReturn(new RazorpayGateway.RazorpayPaymentDetails(
                        "pay_rzp_456", "order_rzp_123", 25000L, "INR", "captured"));
        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RazorpayVerificationRequest request = new RazorpayVerificationRequest(
                "order_rzp_123", "pay_rzp_456", "sig_valid");

        PaymentResponse response = service.verifyPayment(request);

        assertEquals(PaymentStatus.SUCCESS, response.getStatus());
        assertEquals("pay_rzp_456", response.getRazorpayPaymentId());
        verify(orderClient).updateOrderPaymentStatus(
                100L, "SUCCESS", INTERNAL_SECRET);
    }

    @Test
    void verifyPaymentInvalidSignatureMarksFailedWithoutSavingUnverifiedPaymentId() {
        Payment pending = createPayment(1L, 100L, PaymentStatus.PENDING);
        pending.setRazorpayOrderId("order_rzp_123");

        when(repository.findWithLockByRazorpayOrderId("order_rzp_123"))
                .thenReturn(Optional.of(pending));
        when(razorpayGateway.verifyPaymentSignature(
                "order_rzp_123", "pay_rzp_456", "sig_bad"))
                .thenReturn(false);
        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RazorpayVerificationRequest request = new RazorpayVerificationRequest(
                "order_rzp_123", "pay_rzp_456", "sig_bad");

        assertThrows(InvalidPaymentSignatureException.class,
                () -> service.verifyPayment(request));

        assertEquals(PaymentStatus.FAILED, pending.getStatus());
        assertNull(pending.getRazorpayPaymentId());
        verify(orderClient).updateOrderPaymentStatus(
                100L, "FAILED", INTERNAL_SECRET);
    }

    @Test
    void verifyPaymentDuplicateSamePaymentIdIsIdempotentWithoutDuplicateCallback() {
        Payment paid = createPayment(1L, 100L, PaymentStatus.SUCCESS);
        paid.setRazorpayOrderId("order_rzp_123");
        paid.setRazorpayPaymentId("pay_rzp_456");

        when(repository.findWithLockByRazorpayOrderId("order_rzp_123"))
                .thenReturn(Optional.of(paid));

        RazorpayVerificationRequest request = new RazorpayVerificationRequest(
                "order_rzp_123", "pay_rzp_456", "sig_valid");

        PaymentResponse response = service.verifyPayment(request);

        assertEquals(PaymentStatus.SUCCESS, response.getStatus());
        verify(orderClient, never()).updateOrderPaymentStatus(any(), any(), any());
    }

    @Test
    void verifyPaymentDuplicateDifferentPaymentIdThrowsConflict() {
        Payment paid = createPayment(1L, 100L, PaymentStatus.SUCCESS);
        paid.setRazorpayOrderId("order_rzp_123");
        paid.setRazorpayPaymentId("pay_rzp_456");

        when(repository.findWithLockByRazorpayOrderId("order_rzp_123"))
                .thenReturn(Optional.of(paid));

        RazorpayVerificationRequest request = new RazorpayVerificationRequest(
                "order_rzp_123", "pay_rzp_other", "sig_valid");

        assertThrows(DuplicatePaymentException.class,
                () -> service.verifyPayment(request));
    }

    @Test
    void verifyPaymentRejectsMismatchedFeastoOrderId() {
        Payment pending = createPayment(1L, 100L, PaymentStatus.PENDING);
        pending.setRazorpayOrderId("order_rzp_123");

        when(repository.findWithLockByRazorpayOrderId("order_rzp_123"))
                .thenReturn(Optional.of(pending));

        RazorpayVerificationRequest request = new RazorpayVerificationRequest(
                "order_rzp_123", "pay_rzp_456", "sig_valid", 999L);

        assertThrows(InvalidPaymentStateException.class,
                () -> service.verifyPayment(request));
    }

    @Test
    void verifyPaymentRejectsMismatchedAuthoritativeAmountOrOrderFromRazorpay() {
        Payment pending = createPayment(1L, 100L, PaymentStatus.PENDING);
        pending.setRazorpayOrderId("order_rzp_123");

        when(repository.findWithLockByRazorpayOrderId("order_rzp_123"))
                .thenReturn(Optional.of(pending));
        when(razorpayGateway.verifyPaymentSignature(
                "order_rzp_123", "pay_rzp_456", "sig_valid"))
                .thenReturn(true);
        when(razorpayGateway.fetchPaymentDetails("pay_rzp_456"))
                .thenReturn(new RazorpayGateway.RazorpayPaymentDetails(
                        "pay_rzp_456", "order_rzp_123", 100L, "INR", "captured"));

        RazorpayVerificationRequest request = new RazorpayVerificationRequest(
                "order_rzp_123", "pay_rzp_456", "sig_valid");

        assertThrows(InvalidPaymentStateException.class,
                () -> service.verifyPayment(request));
        assertEquals(PaymentStatus.PENDING, pending.getStatus());
        verify(orderClient, never()).updateOrderPaymentStatus(any(), any(), any());
    }

    @Test
    void verifyPaymentSucceedsEvenWhenOrderServiceIsUnavailable() {
        Payment pending = createPayment(1L, 100L, PaymentStatus.PENDING);
        pending.setRazorpayOrderId("order_rzp_123");

        when(repository.findWithLockByRazorpayOrderId("order_rzp_123"))
                .thenReturn(Optional.of(pending));
        when(razorpayGateway.verifyPaymentSignature(
                "order_rzp_123", "pay_rzp_456", "sig_valid"))
                .thenReturn(true);
        when(razorpayGateway.fetchPaymentDetails("pay_rzp_456"))
                .thenReturn(new RazorpayGateway.RazorpayPaymentDetails(
                        "pay_rzp_456", "order_rzp_123", 25000L, "INR", "captured"));
        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(new RuntimeException("OrderService unavailable"))
                .when(orderClient)
                .updateOrderPaymentStatus(100L, "SUCCESS", INTERNAL_SECRET);

        RazorpayVerificationRequest request = new RazorpayVerificationRequest(
                "order_rzp_123", "pay_rzp_456", "sig_valid");

        PaymentResponse response = service.verifyPayment(request);

        assertEquals(PaymentStatus.SUCCESS, response.getStatus());
        verify(orderClient).updateOrderPaymentStatus(
                100L, "SUCCESS", INTERNAL_SECRET);
    }

    @Test
    void recordFailureUpdatesStatusAndNotifiesOrderService() {
        Payment pending = createPayment(1L, 100L, PaymentStatus.PENDING);
        pending.setRazorpayOrderId("order_rzp_123");

        when(repository.findByRazorpayOrderId("order_rzp_123"))
                .thenReturn(Optional.of(pending));
        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentFailureRequest failureRequest = new PaymentFailureRequest(
                null, "order_rzp_123", "Insufficient funds");

        PaymentResponse response = service.recordFailure(failureRequest);

        assertEquals(PaymentStatus.FAILED, response.getStatus());
        assertEquals("Insufficient funds", response.getFailureReason());
        verify(orderClient).updateOrderPaymentStatus(
                100L, "FAILED", INTERNAL_SECRET);
    }

    @Test
    void webhookPaymentCapturedUpdatesPaymentAndOrder() {
        Payment pending = createPayment(1L, 100L, PaymentStatus.PENDING);
        pending.setRazorpayOrderId("order_rzp_789");

        String payload = """
                {
                  "event": "payment.captured",
                  "payload": {
                    "payment": {
                      "entity": {
                        "id": "pay_rzp_999",
                        "order_id": "order_rzp_789"
                      }
                    }
                  }
                }
                """;

        when(razorpayGateway.verifyWebhookSignature(payload, "wh_sig"))
                .thenReturn(true);
        when(repository.findByRazorpayOrderId("order_rzp_789"))
                .thenReturn(Optional.of(pending));
        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        WebhookResponse response = service.handleWebhook(payload, "wh_sig");

        assertEquals("processed", response.getStatus());
        assertEquals("payment.captured", response.getEvent());
        assertEquals(PaymentStatus.SUCCESS, pending.getStatus());
        assertEquals("pay_rzp_999", pending.getRazorpayPaymentId());
        verify(orderClient).updateOrderPaymentStatus(
                100L, "SUCCESS", INTERNAL_SECRET);
    }

    @Test
    void webhookInvalidSignatureThrowsException() {
        when(razorpayGateway.verifyWebhookSignature("{}", "bad_sig"))
                .thenReturn(false);

        assertThrows(InvalidPaymentSignatureException.class,
                () -> service.handleWebhook("{}", "bad_sig"));
    }

    @Test
    void webhookDuplicateEventIdIsIgnoredIdempotently() {
        when(razorpayGateway.verifyWebhookSignature("{}", "good_sig"))
                .thenReturn(true);
        when(webhookEventRepository.existsByEventId("evt_dup_1"))
                .thenReturn(true);

        WebhookResponse response = service.handleWebhook(
                "{}", "good_sig", "evt_dup_1");

        assertEquals("duplicate", response.getStatus());
        verify(repository, never()).save(any());
        verify(orderClient, never()).updateOrderPaymentStatus(any(), any(), any());
    }

    @Test
    void partialRefundUpdatesRefundRecordWithoutMarkingFullRefunded() {
        Payment payment = createPayment(10L, 200L, PaymentStatus.SUCCESS);
        payment.setRazorpayPaymentId("pay_rzp_partial");

        when(repository.findWithLockByPaymentId(10L))
                .thenReturn(Optional.of(payment));
        when(refundRepository.findByPaymentIdOrderByCreatedAtDesc(10L))
                .thenReturn(List.of());
        when(razorpayGateway.refundPayment("pay_rzp_partial", BigDecimal.valueOf(100.0)))
                .thenReturn("rfnd_partial_1");
        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RefundResponse response = service.refund(
                10L, new RefundRequest(BigDecimal.valueOf(100.0), "Missing item"));

        assertEquals(RefundStatus.PROCESSED, response.getStatus());
        assertEquals("rfnd_partial_1", response.getRazorpayRefundId());
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());
    }

    @Test
    void refundExceedingRemainingBalanceIsRejected() {
        Payment payment = createPayment(11L, 201L, PaymentStatus.SUCCESS);
        payment.setRazorpayPaymentId("pay_rzp_over");

        RefundRecord existing = RefundRecord.builder()
                .refundRecordId(1L)
                .paymentId(11L)
                .amount(BigDecimal.valueOf(200.0))
                .status(RefundStatus.PROCESSED)
                .build();

        when(repository.findWithLockByPaymentId(11L))
                .thenReturn(Optional.of(payment));
        when(refundRepository.findByPaymentIdOrderByCreatedAtDesc(11L))
                .thenReturn(List.of(existing));

        assertThrows(InvalidPaymentStateException.class,
                () -> service.refund(11L,
                        new RefundRequest(BigDecimal.valueOf(100.0), "Too much")));
        verify(razorpayGateway, never()).refundPayment(any(), any());
    }

    @Test
    void getByIdReturnsExistingPayment() {
        Payment payment = createPayment(1L, 100L, PaymentStatus.PENDING);
        when(repository.findById(1L)).thenReturn(Optional.of(payment));

        PaymentResponse response = service.getById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getPaymentId());
        assertEquals(100L, response.getOrderId());
        assertEquals(PaymentMethod.UPI, response.getPaymentMethod());
        assertEquals(PaymentStatus.PENDING, response.getStatus());
        assertEquals("TXN-12345678", response.getTransactionReference());
    }

    @Test
    void getByIdThrowsExceptionWhenNotFound() {
        when(repository.findById(999L)).thenReturn(Optional.empty());
        assertThrows(PaymentNotFoundException.class, () -> service.getById(999L));
    }

    @Test
    void getByOrderIdReturnsPaymentList() {
        Payment payment = createPayment(1L, 100L, PaymentStatus.PENDING);
        when(repository.findByOrderId(100L)).thenReturn(List.of(payment));

        List<PaymentResponse> list = service.getByOrderId(100L);

        assertEquals(1, list.size());
        assertEquals(100L, list.get(0).getOrderId());
    }

    @Test
    void markSuccessChangesPendingPaymentToSuccess() {
        Payment payment = createPayment(1L, 100L, PaymentStatus.PENDING);
        when(repository.findById(1L)).thenReturn(Optional.of(payment));
        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = service.markSuccess(1L);

        assertEquals(PaymentStatus.SUCCESS, response.getStatus());
        verify(repository, atLeastOnce()).save(payment);
    }

    @Test
    void markFailedChangesPendingPaymentToFailed() {
        Payment payment = createPayment(2L, 101L, PaymentStatus.PENDING);
        when(repository.findById(2L)).thenReturn(Optional.of(payment));
        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = service.markFailed(2L);

        assertEquals(PaymentStatus.FAILED, response.getStatus());
        verify(repository, atLeastOnce()).save(payment);
    }

    @Test
    void refundCallsRazorpayAndMarksRefunded() {
        Payment payment = createPayment(3L, 102L, PaymentStatus.SUCCESS);
        payment.setRazorpayPaymentId("pay_rzp_333");

        when(repository.findById(3L)).thenReturn(Optional.of(payment));
        when(razorpayGateway.refundPayment(eq("pay_rzp_333"), any()))
                .thenReturn("rfnd_001");
        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = service.refund(3L);

        assertEquals(PaymentStatus.REFUNDED, response.getStatus());
        assertEquals("rfnd_001", response.getRefundId());
        verify(repository).save(payment);
    }

    @Test
    void cannotMarkSuccessfulPaymentAsFailed() {
        Payment payment = createPayment(4L, 103L, PaymentStatus.SUCCESS);
        when(repository.findById(4L)).thenReturn(Optional.of(payment));

        assertThrows(IllegalStateException.class, () -> service.markFailed(4L));
    }

    @Test
    void cannotRefundPendingPayment() {
        Payment payment = createPayment(5L, 104L, PaymentStatus.PENDING);
        when(repository.findById(5L)).thenReturn(Optional.of(payment));

        assertThrows(IllegalStateException.class, () -> service.refund(5L));
    }

    @Test
    void cannotRefundFailedPayment() {
        Payment payment = createPayment(6L, 105L, PaymentStatus.FAILED);
        when(repository.findById(6L)).thenReturn(Optional.of(payment));

        assertThrows(IllegalStateException.class, () -> service.refund(6L));
    }

    @Test
    void cannotMarkRefundedPaymentAsSuccess() {
        Payment payment = createPayment(7L, 106L, PaymentStatus.REFUNDED);
        when(repository.findById(7L)).thenReturn(Optional.of(payment));

        assertThrows(IllegalStateException.class, () -> service.markSuccess(7L));
    }

    private Payment createPayment(
            Long paymentId,
            Long orderId,
            PaymentStatus status) {
        return Payment.builder()
                .paymentId(paymentId)
                .orderId(orderId)
                .amount(BigDecimal.valueOf(250.0))
                .currency("INR")
                .paymentMethod(PaymentMethod.UPI)
                .status(status)
                .transactionReference("TXN-12345678")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }
}
