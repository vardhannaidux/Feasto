package com.klef.sdp.payment.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.klef.sdp.payment.dto.PaymentRequest;
import com.klef.sdp.payment.dto.PaymentResponse;
import com.klef.sdp.payment.entity.Payment;
import com.klef.sdp.payment.entity.PaymentStatus;
import com.klef.sdp.payment.exception.PaymentNotFoundException;
import com.klef.sdp.payment.repository.PaymentRepository;

@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository repository;

    public PaymentServiceImpl(PaymentRepository repository) {
        this.repository = repository;
    }

    @Override
    public PaymentResponse create(PaymentRequest request) {

        LocalDateTime now = LocalDateTime.now();

        Payment payment = Payment.builder()
                .orderId(request.getOrderId())
                .amount(request.getAmount())
                .paymentMethod(request.getPaymentMethod())
                .status(PaymentStatus.PENDING)
                .transactionReference(generateTransactionReference())
                .createdAt(now)
                .updatedAt(now)
                .build();

        return mapToResponse(repository.save(payment));
    }

    @Override
    public PaymentResponse getById(Long paymentId) {

        Payment payment = findPayment(paymentId);

        return mapToResponse(payment);
    }

    @Override
    public List<PaymentResponse> getByOrderId(Long orderId) {

        return repository.findByOrderId(orderId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public PaymentResponse markSuccess(Long paymentId) {

        Payment payment = findPayment(paymentId);

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new IllegalStateException(
                    "Only pending payments can be marked as successful"
            );
        }

        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setUpdatedAt(LocalDateTime.now());

        return mapToResponse(repository.save(payment));
    }

    @Override
    public PaymentResponse markFailed(Long paymentId) {

        Payment payment = findPayment(paymentId);

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new IllegalStateException(
                    "Only pending payments can be marked as failed"
            );
        }

        payment.setStatus(PaymentStatus.FAILED);
        payment.setUpdatedAt(LocalDateTime.now());

        return mapToResponse(repository.save(payment));
    }

    @Override
    public PaymentResponse refund(Long paymentId) {

        Payment payment = findPayment(paymentId);

        if (payment.getStatus() != PaymentStatus.SUCCESS) {
            throw new IllegalStateException(
                    "Only successful payments can be refunded"
            );
        }

        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setUpdatedAt(LocalDateTime.now());

        return mapToResponse(repository.save(payment));
    }

    private Payment findPayment(Long paymentId) {

        return repository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found with id: " + paymentId
                ));
    }

    private String generateTransactionReference() {

        return "TXN-" + UUID.randomUUID()
                .toString()
                .substring(0, 8)
                .toUpperCase();
    }

    private PaymentResponse mapToResponse(Payment payment) {

        return PaymentResponse.builder()
                .paymentId(payment.getPaymentId())
                .orderId(payment.getOrderId())
                .amount(payment.getAmount())
                .paymentMethod(payment.getPaymentMethod())
                .status(payment.getStatus())
                .transactionReference(payment.getTransactionReference())
                .createdAt(payment.getCreatedAt())
                .updatedAt(payment.getUpdatedAt())
                .build();
    }
}