package com.klef.sdp.payment.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.klef.sdp.payment.entity.PaymentWebhookEvent;

public interface PaymentWebhookEventRepository
        extends JpaRepository<PaymentWebhookEvent, Long> {

    boolean existsByEventId(String eventId);

    Optional<PaymentWebhookEvent> findByEventId(String eventId);
}

