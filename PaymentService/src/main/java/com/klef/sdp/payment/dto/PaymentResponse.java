package com.klef.sdp.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.klef.sdp.payment.entity.PaymentMethod;
import com.klef.sdp.payment.entity.PaymentStatus;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class PaymentResponse {

    private Long paymentId;

    private Long orderId;

    private BigDecimal amount;

    private PaymentMethod paymentMethod;

    private PaymentStatus status;

    private String transactionReference;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}