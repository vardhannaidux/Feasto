package com.klef.sdp.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.klef.sdp.payment.entity.PaymentMethod;
import com.klef.sdp.payment.entity.PaymentStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResponse {

    private Long paymentId;

    private Long orderId;

    private Long userId;

    private BigDecimal amount;

    private String currency;

    private PaymentMethod paymentMethod;

    private PaymentStatus status;

    private String transactionReference;

    private String razorpayOrderId;

    private String razorpayPaymentId;

    private String razorpayKeyId;

    private String refundId;

    private String failureReason;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
