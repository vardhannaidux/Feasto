package com.klef.sdp.payment.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "payment_webhook_events",
    indexes = {
        @Index(name = "idx_webhook_razorpay_order_id", columnList = "razorpayOrderId"),
        @Index(name = "idx_webhook_razorpay_payment_id", columnList = "razorpayPaymentId")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String eventId;

    @Column(nullable = false, length = 100)
    private String eventType;

    private String razorpayOrderId;

    private String razorpayPaymentId;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(columnDefinition = "TEXT")
    private String payload;

    @Column(length = 500)
    private String errorMessage;

    @Column(nullable = false)
    private LocalDateTime receivedAt;

    private LocalDateTime processedAt;
}

