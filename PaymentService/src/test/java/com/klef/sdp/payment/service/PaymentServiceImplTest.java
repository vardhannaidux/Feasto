package com.klef.sdp.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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

import com.klef.sdp.payment.dto.PaymentRequest;
import com.klef.sdp.payment.dto.PaymentResponse;
import com.klef.sdp.payment.entity.Payment;
import com.klef.sdp.payment.entity.PaymentMethod;
import com.klef.sdp.payment.entity.PaymentStatus;
import com.klef.sdp.payment.exception.PaymentNotFoundException;
import com.klef.sdp.payment.repository.PaymentRepository;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock
    private PaymentRepository repository;

    private PaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PaymentServiceImpl(repository);
    }

    @Test
    void createPaymentSuccessfullySavesPaymentRecord() {

        PaymentRequest request = new PaymentRequest(
                100L,
                BigDecimal.valueOf(250.0),
                PaymentMethod.UPI
        );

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
        assertEquals(PaymentMethod.UPI, response.getPaymentMethod());
        assertEquals(PaymentStatus.PENDING, response.getStatus());
        assertNotNull(response.getTransactionReference());

        ArgumentCaptor<Payment> captor =
                ArgumentCaptor.forClass(Payment.class);

        verify(repository).save(captor.capture());

        Payment saved = captor.getValue();

        assertEquals(100L, saved.getOrderId());
        assertEquals(BigDecimal.valueOf(250.0), saved.getAmount());
        assertEquals(PaymentMethod.UPI, saved.getPaymentMethod());
        assertEquals(PaymentStatus.PENDING, saved.getStatus());
        assertNotNull(saved.getTransactionReference());
        assertNotNull(saved.getCreatedAt());
        assertNotNull(saved.getUpdatedAt());
    }

    @Test
    void transactionReferenceStartsWithTxn() {

        PaymentRequest request = new PaymentRequest(
                101L,
                BigDecimal.valueOf(500.0),
                PaymentMethod.CARD
        );

        when(repository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            payment.setPaymentId(2L);
            return payment;
        });

        PaymentResponse response = service.create(request);

        assertNotNull(response.getTransactionReference());
        assertEquals(
                true,
                response.getTransactionReference().startsWith("TXN-")
        );
    }

    @Test
    void getByIdReturnsExistingPayment() {

        Payment payment = createPayment(
                1L,
                100L,
                PaymentStatus.PENDING
        );

        when(repository.findById(1L))
                .thenReturn(Optional.of(payment));

        PaymentResponse response = service.getById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getPaymentId());
        assertEquals(100L, response.getOrderId());
        assertEquals(PaymentMethod.UPI, response.getPaymentMethod());
        assertEquals(PaymentStatus.PENDING, response.getStatus());
        assertEquals(
                "TXN-12345678",
                response.getTransactionReference()
        );
    }

    @Test
    void getByIdThrowsExceptionWhenNotFound() {

        when(repository.findById(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                PaymentNotFoundException.class,
                () -> service.getById(999L)
        );
    }

    @Test
    void getByOrderIdReturnsPaymentList() {

        Payment payment = createPayment(
                1L,
                100L,
                PaymentStatus.PENDING
        );

        when(repository.findByOrderId(100L))
                .thenReturn(List.of(payment));

        List<PaymentResponse> list =
                service.getByOrderId(100L);

        assertEquals(1, list.size());
        assertEquals(100L, list.get(0).getOrderId());
        assertEquals(
                PaymentMethod.UPI,
                list.get(0).getPaymentMethod()
        );
        assertEquals(
                PaymentStatus.PENDING,
                list.get(0).getStatus()
        );
    }

    @Test
    void markSuccessChangesPendingPaymentToSuccess() {

        Payment payment = createPayment(
                1L,
                100L,
                PaymentStatus.PENDING
        );

        when(repository.findById(1L))
                .thenReturn(Optional.of(payment));

        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = service.markSuccess(1L);

        assertEquals(PaymentStatus.SUCCESS, response.getStatus());
        verify(repository).save(payment);
    }

    @Test
    void markFailedChangesPendingPaymentToFailed() {

        Payment payment = createPayment(
                2L,
                101L,
                PaymentStatus.PENDING
        );

        when(repository.findById(2L))
                .thenReturn(Optional.of(payment));

        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = service.markFailed(2L);

        assertEquals(PaymentStatus.FAILED, response.getStatus());
        verify(repository).save(payment);
    }

    @Test
    void refundChangesSuccessfulPaymentToRefunded() {

        Payment payment = createPayment(
                3L,
                102L,
                PaymentStatus.SUCCESS
        );

        when(repository.findById(3L))
                .thenReturn(Optional.of(payment));

        when(repository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = service.refund(3L);

        assertEquals(PaymentStatus.REFUNDED, response.getStatus());
        verify(repository).save(payment);
    }

    @Test
    void cannotMarkSuccessfulPaymentAsFailed() {

        Payment payment = createPayment(
                4L,
                103L,
                PaymentStatus.SUCCESS
        );

        when(repository.findById(4L))
                .thenReturn(Optional.of(payment));

        assertThrows(
                IllegalStateException.class,
                () -> service.markFailed(4L)
        );
    }

    @Test
    void cannotRefundPendingPayment() {

        Payment payment = createPayment(
                5L,
                104L,
                PaymentStatus.PENDING
        );

        when(repository.findById(5L))
                .thenReturn(Optional.of(payment));

        assertThrows(
                IllegalStateException.class,
                () -> service.refund(5L)
        );
    }

    @Test
    void cannotRefundFailedPayment() {

        Payment payment = createPayment(
                6L,
                105L,
                PaymentStatus.FAILED
        );

        when(repository.findById(6L))
                .thenReturn(Optional.of(payment));

        assertThrows(
                IllegalStateException.class,
                () -> service.refund(6L)
        );
    }

    @Test
    void cannotMarkRefundedPaymentAsSuccess() {

        Payment payment = createPayment(
                7L,
                106L,
                PaymentStatus.REFUNDED
        );

        when(repository.findById(7L))
                .thenReturn(Optional.of(payment));

        assertThrows(
                IllegalStateException.class,
                () -> service.markSuccess(7L)
        );
    }

    private Payment createPayment(
            Long paymentId,
            Long orderId,
            PaymentStatus status
    ) {

        return Payment.builder()
                .paymentId(paymentId)
                .orderId(orderId)
                .amount(BigDecimal.valueOf(250.0))
                .paymentMethod(PaymentMethod.UPI)
                .status(status)
                .transactionReference("TXN-12345678")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }
}