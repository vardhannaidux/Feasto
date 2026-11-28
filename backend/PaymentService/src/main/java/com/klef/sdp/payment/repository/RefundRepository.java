package com.klef.sdp.payment.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.klef.sdp.payment.entity.RefundRecord;

public interface RefundRepository extends JpaRepository<RefundRecord, Long> {

    List<RefundRecord> findByPaymentIdOrderByCreatedAtDesc(Long paymentId);

    List<RefundRecord> findByOrderIdOrderByCreatedAtDesc(Long orderId);

    Optional<RefundRecord> findByRazorpayRefundId(String razorpayRefundId);
}

