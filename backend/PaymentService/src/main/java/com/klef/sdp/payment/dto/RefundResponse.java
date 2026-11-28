package com.klef.sdp.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.klef.sdp.payment.entity.RefundStatus;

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
public class RefundResponse {

    private Long refundRecordId;
    private Long paymentId;
    private Long orderId;
    private BigDecimal amount;
    private String currency;
    private RefundStatus status;
    private String razorpayRefundId;
    private String reason;
    private String initiatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

