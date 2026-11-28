package com.klef.sdp.payment.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.json.JSONException;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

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
import com.klef.sdp.payment.security.JwtUserDetails;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository repository;
    private final RazorpayGateway razorpayGateway;
    private final RazorpayProperties razorpayProperties;
    private final OrderClient orderClient;
    private final String internalServiceSecret;
    private final TransactionTemplate transactionTemplate;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final RefundRepository refundRepository;

    public PaymentServiceImpl(
            PaymentRepository repository,
            RazorpayGateway razorpayGateway,
            RazorpayProperties razorpayProperties,
            OrderClient orderClient,
            String internalServiceSecret) {
        this(repository, razorpayGateway, razorpayProperties,
                orderClient, internalServiceSecret, null, null, null);
    }

    @Autowired
    public PaymentServiceImpl(
            PaymentRepository repository,
            RazorpayGateway razorpayGateway,
            RazorpayProperties razorpayProperties,
            OrderClient orderClient,
            @Value("${internal.service.secret:feasto-internal-secret-change-me}")
            String internalServiceSecret,
            TransactionTemplate transactionTemplate,
            PaymentWebhookEventRepository webhookEventRepository,
            RefundRepository refundRepository) {
        this.repository = repository;
        this.razorpayGateway = razorpayGateway;
        this.razorpayProperties = razorpayProperties;
        this.orderClient = orderClient;
        this.internalServiceSecret = internalServiceSecret;
        this.transactionTemplate = transactionTemplate;
        this.webhookEventRepository = webhookEventRepository;
        this.refundRepository = refundRepository;
    }

    @Override
    @Transactional
    public PaymentResponse create(PaymentRequest request) {
        if (StringUtils.hasText(request.getIdempotencyKey())) {
            Optional<Payment> existingByKey =
                    repository.findByIdempotencyKey(request.getIdempotencyKey());
            if (existingByKey.isPresent()) {
                return mapToResponse(existingByKey.get());
            }
        }

        List<Payment> existingPayments = repository.findByOrderId(request.getOrderId());
        for (Payment existing : existingPayments) {
            if (existing.getStatus() == PaymentStatus.SUCCESS) {
                throw new DuplicatePaymentException(
                        "Payment already completed for order: " + request.getOrderId());
            }
            if (existing.getStatus() == PaymentStatus.PENDING
                    && existing.getAmount().compareTo(request.getAmount()) == 0) {
                return mapToResponse(existing);
            }
        }

        String currency = StringUtils.hasText(request.getCurrency())
                ? request.getCurrency().trim().toUpperCase()
                : razorpayProperties.getCurrency();
        String transactionReference = generateTransactionReference();

        String razorpayOrderId = null;
        if (request.getPaymentMethod() != PaymentMethod.CASH_ON_DELIVERY) {
            razorpayOrderId = razorpayGateway.createOrder(
                    request.getAmount(),
                    currency,
                    transactionReference);
        }

        LocalDateTime now = LocalDateTime.now();
        Payment payment = Payment.builder()
                .orderId(request.getOrderId())
                .userId(extractAuthenticatedUserId())
                .amount(request.getAmount())
                .currency(currency)
                .paymentMethod(request.getPaymentMethod())
                .status(PaymentStatus.PENDING)
                .transactionReference(transactionReference)
                .razorpayOrderId(razorpayOrderId)
                .idempotencyKey(StringUtils.hasText(request.getIdempotencyKey())
                        ? request.getIdempotencyKey()
                        : null)
                .orderSynced(true)
                .createdAt(now)
                .updatedAt(now)
                .build();

        return mapToResponse(repository.save(payment));
    }

    @Override
    public PaymentResponse verifyPayment(RazorpayVerificationRequest request) {
        VerificationOutcome outcome = inTransaction(() -> {
            Payment payment = repository.findWithLockByRazorpayOrderId(
                            request.getRazorpayOrderId())
                    .orElseThrow(() -> new PaymentNotFoundException(
                            "Payment not found for Razorpay order: "
                                    + request.getRazorpayOrderId()));

            ensureCustomerOwnsPayment(payment);

            if (request.getOrderId() != null
                    && !request.getOrderId().equals(payment.getOrderId())) {
                throw new InvalidPaymentStateException(
                        "Razorpay order does not belong to order: "
                                + request.getOrderId());
            }

            if (payment.getStatus() == PaymentStatus.SUCCESS) {
                if (request.getRazorpayPaymentId().equals(
                        payment.getRazorpayPaymentId())) {
                    return new VerificationOutcome(
                            mapToResponse(payment), null, null, null, false);
                }
                throw new DuplicatePaymentException(
                        "Payment already completed for order: "
                                + payment.getOrderId());
            }

            if (payment.getStatus() != PaymentStatus.PENDING) {
                throw new InvalidPaymentStateException(
                        "Payment cannot be verified in status: "
                                + payment.getStatus());
            }

            boolean validSignature = razorpayGateway.verifyPaymentSignature(
                    request.getRazorpayOrderId(),
                    request.getRazorpayPaymentId(),
                    request.getRazorpaySignature());

            if (!validSignature) {
                payment.setStatus(PaymentStatus.FAILED);
                payment.setFailureReason("Invalid Razorpay payment signature");
                payment.setOrderSynced(false);
                payment.setUpdatedAt(LocalDateTime.now());
                Payment failed = repository.save(payment);
                return new VerificationOutcome(
                        null, failed.getPaymentId(), failed.getOrderId(), "FAILED", true);
            }

            validateAuthoritativePaymentDetails(
                    payment, request.getRazorpayPaymentId());

            payment.setStatus(PaymentStatus.SUCCESS);
            payment.setRazorpayPaymentId(request.getRazorpayPaymentId());
            payment.setRazorpaySignature(request.getRazorpaySignature());
            payment.setFailureReason(null);
            payment.setOrderSynced(false);
            payment.setUpdatedAt(LocalDateTime.now());

            Payment saved = repository.save(payment);
            return new VerificationOutcome(
                    mapToResponse(saved), saved.getPaymentId(),
                    saved.getOrderId(), "SUCCESS", false);
        });

        if (outcome.notifyStatus() != null) {
            notifyOrderServiceAndMarkSynced(
                    outcome.paymentId(), outcome.orderId(), outcome.notifyStatus());
        }
        if (outcome.invalidSignature()) {
            throw new InvalidPaymentSignatureException(
                    "Invalid Razorpay payment signature");
        }
        return outcome.response();
    }

    @Override
    public PaymentResponse recordFailure(PaymentFailureRequest request) {
        VerificationOutcome outcome = inTransaction(() -> {
            Payment payment;
            if (request.getPaymentId() != null) {
                payment = findPayment(request.getPaymentId());
            } else if (StringUtils.hasText(request.getRazorpayOrderId())) {
                payment = findWithLockOrFallback(request.getRazorpayOrderId())
                        .orElseThrow(() -> new PaymentNotFoundException(
                                "Payment not found for Razorpay order: "
                                        + request.getRazorpayOrderId()));
            } else {
                throw new IllegalArgumentException(
                        "Either paymentId or razorpayOrderId must be provided");
            }

            ensureCustomerOwnsPayment(payment);

            if (payment.getStatus() == PaymentStatus.FAILED) {
                return new VerificationOutcome(
                        mapToResponse(payment), null, null, null, false);
            }
            if (payment.getStatus() != PaymentStatus.PENDING) {
                throw new InvalidPaymentStateException(
                        "Only pending payments can be marked as failed");
            }

            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason(StringUtils.hasText(request.getReason())
                    ? request.getReason()
                    : "Payment failed by customer/gateway");
            payment.setOrderSynced(false);
            payment.setUpdatedAt(LocalDateTime.now());

            Payment saved = repository.save(payment);
            return new VerificationOutcome(
                    mapToResponse(saved), saved.getPaymentId(),
                    saved.getOrderId(), "FAILED", false);
        });

        if (outcome.notifyStatus() != null) {
            notifyOrderServiceAndMarkSynced(
                    outcome.paymentId(), outcome.orderId(), outcome.notifyStatus());
        }
        return outcome.response();
    }

    @Override
    public WebhookResponse handleWebhook(String payload, String signature) {
        return handleWebhook(payload, signature, null);
    }

    @Override
    public WebhookResponse handleWebhook(
            String payload,
            String signature,
            String eventId) {
        if (!StringUtils.hasText(signature)
                || !razorpayGateway.verifyWebhookSignature(payload, signature)) {
            throw new InvalidPaymentSignatureException(
                    "Invalid Razorpay webhook signature");
        }

        JSONObject root;
        try {
            root = new JSONObject(payload);
        } catch (JSONException ex) {
            throw new IllegalArgumentException("Malformed webhook JSON payload", ex);
        }

        String event = root.optString("event", "");
        JSONObject payloadObj = root.optJSONObject("payload");
        String effectiveEventId = StringUtils.hasText(eventId)
                ? eventId.trim()
                : sha256(payload);

        if (webhookEventRepository != null
                && webhookEventRepository.existsByEventId(effectiveEventId)) {
            return WebhookResponse.builder()
                    .status("duplicate")
                    .event(event)
                    .message("Webhook event already processed")
                    .build();
        }

        PaymentWebhookEvent eventRecord = persistReceivedEvent(
                effectiveEventId, event, payloadObj, payload);
        if (eventRecord != null && "DUPLICATE".equals(eventRecord.getStatus())) {
            return WebhookResponse.builder()
                    .status("duplicate")
                    .event(event)
                    .message("Webhook event already processed")
                    .build();
        }

        if (payloadObj == null) {
            updateWebhookEventStatus(eventRecord, "IGNORED", "Missing payload body");
            return WebhookResponse.builder()
                    .status("ignored")
                    .event(event)
                    .message("Missing payload body")
                    .build();
        }

        OrderNotification notification;
        try {
            notification = inTransaction(() -> {
                OrderNotification result = switch (event) {
                    case "payment.captured", "order.paid" ->
                            handlePaymentCapturedWebhook(payloadObj);
                    case "payment.failed" -> handlePaymentFailedWebhook(payloadObj);
                    case "refund.processed" -> {
                        handleRefundProcessedWebhook(payloadObj);
                        yield null;
                    }
                    default -> {
                        log.info("Ignoring unhandled Razorpay webhook event: {}", event);
                        yield null;
                    }
                };
                updateWebhookEventStatus(eventRecord, "PROCESSED", null);
                return result;
            });
        } catch (RuntimeException ex) {
            updateWebhookEventStatus(eventRecord, "FAILED", ex.getMessage());
            throw ex;
        }

        if (notification != null) {
            notifyOrderServiceAndMarkSynced(
                    notification.paymentId(),
                    notification.orderId(),
                    notification.status());
        }

        return WebhookResponse.builder()
                .status("processed")
                .event(event)
                .message("Webhook processed successfully")
                .build();
    }

    @Override
    public PaymentResponse getById(Long paymentId) {
        Payment payment = findPayment(paymentId);
        ensureCustomerOwnsPayment(payment);
        return mapToResponse(payment);
    }

    @Override
    public List<PaymentResponse> getByOrderId(Long orderId) {
        List<Payment> payments = repository.findByOrderId(orderId);
        payments.forEach(this::ensureCustomerOwnsPayment);
        return payments.stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public PaymentResponse getByRazorpayOrderId(String razorpayOrderId) {
        Payment payment = repository.findByRazorpayOrderId(razorpayOrderId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found for Razorpay order: " + razorpayOrderId));
        ensureCustomerOwnsPayment(payment);
        return mapToResponse(payment);
    }

    @Override
    public List<PaymentResponse> getAllPayments() {
        return repository.findAll().stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public PaymentResponse markSuccess(Long paymentId) {
        Payment saved = inTransaction(() -> {
            Payment payment = findPayment(paymentId);
            if (payment.getStatus() != PaymentStatus.PENDING) {
                throw new IllegalStateException(
                        "Only pending payments can be marked as successful");
            }
            payment.setStatus(PaymentStatus.SUCCESS);
            payment.setOrderSynced(false);
            payment.setUpdatedAt(LocalDateTime.now());
            return repository.save(payment);
        });
        notifyOrderServiceAndMarkSynced(
                saved.getPaymentId(), saved.getOrderId(), "SUCCESS");
        return mapToResponse(saved);
    }

    @Override
    public PaymentResponse markFailed(Long paymentId) {
        Payment saved = inTransaction(() -> {
            Payment payment = findPayment(paymentId);
            if (payment.getStatus() != PaymentStatus.PENDING) {
                throw new IllegalStateException(
                        "Only pending payments can be marked as failed");
            }
            payment.setStatus(PaymentStatus.FAILED);
            payment.setOrderSynced(false);
            payment.setUpdatedAt(LocalDateTime.now());
            return repository.save(payment);
        });
        notifyOrderServiceAndMarkSynced(
                saved.getPaymentId(), saved.getOrderId(), "FAILED");
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public PaymentResponse refund(Long paymentId) {
        Payment payment = findPayment(paymentId);

        if (payment.getStatus() != PaymentStatus.SUCCESS) {
            throw new IllegalStateException(
                    "Only successful payments can be refunded");
        }

        if (StringUtils.hasText(payment.getRazorpayPaymentId())) {
            String refundId = razorpayGateway.refundPayment(
                    payment.getRazorpayPaymentId(),
                    payment.getAmount());
            payment.setRefundId(refundId);
            saveRefundRecord(payment, refundId, payment.getAmount(),
                    RefundStatus.PROCESSED, "Full refund");
        }

        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setUpdatedAt(LocalDateTime.now());

        return mapToResponse(repository.save(payment));
    }

    @Override
    public RefundResponse refund(Long paymentId, RefundRequest request) {
        Payment payment = inTransaction(() -> {
            Payment locked = repository.findWithLockByPaymentId(paymentId)
                    .orElseGet(() -> findPayment(paymentId));
            if (locked.getStatus() != PaymentStatus.SUCCESS) {
                throw new InvalidPaymentStateException(
                        "Only successful payments can be refunded");
            }
            return locked;
        });

        BigDecimal alreadyRefunded = calculateRefundedAmount(payment.getPaymentId());
        BigDecimal remaining = payment.getAmount().subtract(alreadyRefunded);
        BigDecimal requestedAmount = (request != null && request.getAmount() != null)
                ? request.getAmount()
                : remaining;

        if (requestedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidPaymentStateException(
                    "Refund amount must be greater than zero");
        }
        if (requestedAmount.compareTo(remaining) > 0) {
            throw new InvalidPaymentStateException(
                    "Refund amount exceeds remaining refundable balance of "
                            + remaining);
        }

        String razorpayRefundId = null;
        if (StringUtils.hasText(payment.getRazorpayPaymentId())) {
            razorpayRefundId = razorpayGateway.refundPayment(
                    payment.getRazorpayPaymentId(),
                    requestedAmount);
        }

        String finalRefundId = razorpayRefundId;
        String reason = (request != null && StringUtils.hasText(request.getReason()))
                ? request.getReason().trim()
                : "Refund initiated by administrator";

        return inTransaction(() -> {
            Payment locked = repository.findWithLockByPaymentId(paymentId)
                    .orElseGet(() -> findPayment(paymentId));
            if (StringUtils.hasText(finalRefundId)) {
                locked.setRefundId(finalRefundId);
            }
            if (alreadyRefunded.add(requestedAmount)
                    .compareTo(locked.getAmount()) >= 0) {
                locked.setStatus(PaymentStatus.REFUNDED);
            }
            locked.setUpdatedAt(LocalDateTime.now());
            repository.save(locked);

            RefundRecord record = saveRefundRecord(
                    locked, finalRefundId, requestedAmount,
                    RefundStatus.PROCESSED, reason);
            return mapToRefundResponse(record);
        });
    }

    @Override
    public List<RefundResponse> getRefundsByPaymentId(Long paymentId) {
        Payment payment = findPayment(paymentId);
        ensureCustomerOwnsPayment(payment);
        if (refundRepository == null) {
            return List.of();
        }
        return refundRepository.findByPaymentIdOrderByCreatedAtDesc(paymentId)
                .stream()
                .map(this::mapToRefundResponse)
                .toList();
    }

    @Override
    public List<RefundResponse> getRefundsByOrderId(Long orderId) {
        List<Payment> payments = repository.findByOrderId(orderId);
        payments.forEach(this::ensureCustomerOwnsPayment);
        if (refundRepository == null) {
            return List.of();
        }
        return refundRepository.findByOrderIdOrderByCreatedAtDesc(orderId)
                .stream()
                .map(this::mapToRefundResponse)
                .toList();
    }

    @Scheduled(fixedDelay = 30000)
    public void retryUnsyncedOrderNotifications() {
        List<Payment> unsynced = repository.findByOrderSyncedFalseAndStatusIn(
                List.of(PaymentStatus.SUCCESS, PaymentStatus.FAILED));
        for (Payment payment : unsynced) {
            notifyOrderServiceAndMarkSynced(
                    payment.getPaymentId(),
                    payment.getOrderId(),
                    payment.getStatus().name());
        }
    }

    private OrderNotification handlePaymentCapturedWebhook(JSONObject payloadObj) {
        JSONObject paymentEntity = extractEntity(payloadObj, "payment");
        JSONObject orderEntity = extractEntity(payloadObj, "order");

        String razorpayOrderId = paymentEntity != null
                ? paymentEntity.optString("order_id", null)
                : null;
        if (!StringUtils.hasText(razorpayOrderId) && orderEntity != null) {
            razorpayOrderId = orderEntity.optString("id", null);
        }
        String razorpayPaymentId = paymentEntity != null
                ? paymentEntity.optString("id", null)
                : null;

        Optional<Payment> optionalPayment = StringUtils.hasText(razorpayOrderId)
                ? findWithLockOrFallback(razorpayOrderId)
                : Optional.empty();

        if (optionalPayment.isEmpty()) {
            log.warn("Webhook payment.captured: no payment found for razorpayOrderId={}",
                    razorpayOrderId);
            return null;
        }

        Payment payment = optionalPayment.get();
        if (payment.getStatus() == PaymentStatus.SUCCESS
                || payment.getStatus() == PaymentStatus.REFUNDED) {
            return null;
        }

        payment.setStatus(PaymentStatus.SUCCESS);
        if (StringUtils.hasText(razorpayPaymentId)) {
            payment.setRazorpayPaymentId(razorpayPaymentId);
        }
        payment.setFailureReason(null);
        payment.setOrderSynced(false);
        payment.setUpdatedAt(LocalDateTime.now());
        Payment saved = repository.save(payment);

        return new OrderNotification(
                saved.getPaymentId(), saved.getOrderId(), "SUCCESS");
    }

    private OrderNotification handlePaymentFailedWebhook(JSONObject payloadObj) {
        JSONObject paymentEntity = extractEntity(payloadObj, "payment");
        if (paymentEntity == null) {
            return null;
        }
        String razorpayOrderId = paymentEntity.optString("order_id", null);
        String razorpayPaymentId = paymentEntity.optString("id", null);
        String errorDescription = paymentEntity.optString(
                "error_description", "Payment failed");

        Optional<Payment> optionalPayment = StringUtils.hasText(razorpayOrderId)
                ? findWithLockOrFallback(razorpayOrderId)
                : Optional.empty();

        if (optionalPayment.isEmpty()) {
            log.warn("Webhook payment.failed: no payment found for razorpayOrderId={}",
                    razorpayOrderId);
            return null;
        }

        Payment payment = optionalPayment.get();
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return null;
        }

        payment.setStatus(PaymentStatus.FAILED);
        if (StringUtils.hasText(razorpayPaymentId)) {
            payment.setRazorpayPaymentId(razorpayPaymentId);
        }
        payment.setFailureReason(errorDescription);
        payment.setOrderSynced(false);
        payment.setUpdatedAt(LocalDateTime.now());
        Payment saved = repository.save(payment);

        return new OrderNotification(
                saved.getPaymentId(), saved.getOrderId(), "FAILED");
    }

    private void handleRefundProcessedWebhook(JSONObject payloadObj) {
        JSONObject refundEntity = extractEntity(payloadObj, "refund");
        if (refundEntity == null) {
            return;
        }
        String razorpayPaymentId = refundEntity.optString("payment_id", null);
        String refundId = refundEntity.optString("id", null);
        long refundSubunits = refundEntity.optLong("amount", 0L);

        if (refundRepository != null && StringUtils.hasText(refundId)) {
            refundRepository.findByRazorpayRefundId(refundId).ifPresent(rec -> {
                rec.setStatus(RefundStatus.PROCESSED);
                rec.setUpdatedAt(LocalDateTime.now());
                refundRepository.save(rec);
            });
        }

        if (!StringUtils.hasText(razorpayPaymentId)) {
            return;
        }

        repository.findByRazorpayPaymentId(razorpayPaymentId).ifPresent(payment -> {
            if (payment.getStatus() == PaymentStatus.SUCCESS) {
                BigDecimal refundAmt = refundSubunits > 0
                        ? BigDecimal.valueOf(refundSubunits)
                                .divide(BigDecimal.valueOf(100))
                        : payment.getAmount();
                if (refundAmt.compareTo(payment.getAmount()) >= 0) {
                    payment.setStatus(PaymentStatus.REFUNDED);
                }
                if (StringUtils.hasText(refundId)) {
                    payment.setRefundId(refundId);
                }
                payment.setUpdatedAt(LocalDateTime.now());
                repository.save(payment);
            }
        });
    }

    private Optional<Payment> findWithLockOrFallback(String razorpayOrderId) {
        Optional<Payment> locked =
                repository.findWithLockByRazorpayOrderId(razorpayOrderId);
        return locked.isPresent()
                ? locked
                : repository.findByRazorpayOrderId(razorpayOrderId);
    }

    private BigDecimal calculateRefundedAmount(Long paymentId) {
        if (refundRepository == null) {
            return BigDecimal.ZERO;
        }
        return refundRepository.findByPaymentIdOrderByCreatedAtDesc(paymentId)
                .stream()
                .filter(r -> r.getStatus() != RefundStatus.FAILED)
                .map(RefundRecord::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private RefundRecord saveRefundRecord(
            Payment payment,
            String razorpayRefundId,
            BigDecimal amount,
            RefundStatus status,
            String reason) {
        LocalDateTime now = LocalDateTime.now();
        RefundRecord record = RefundRecord.builder()
                .paymentId(payment.getPaymentId())
                .orderId(payment.getOrderId())
                .userId(payment.getUserId())
                .razorpayPaymentId(payment.getRazorpayPaymentId())
                .razorpayRefundId(razorpayRefundId)
                .amount(amount)
                .currency(payment.getCurrency())
                .status(status)
                .reason(reason)
                .initiatedBy(extractAuthenticatedUsername())
                .createdAt(now)
                .updatedAt(now)
                .build();
        if (refundRepository == null) {
            return record;
        }
        return refundRepository.save(record);
    }

    private PaymentWebhookEvent persistReceivedEvent(
            String eventId,
            String eventType,
            JSONObject payloadObj,
            String rawPayload) {
        if (webhookEventRepository == null) {
            return null;
        }
        JSONObject paymentEntity = payloadObj != null
                ? extractEntity(payloadObj, "payment")
                : null;
        PaymentWebhookEvent event = PaymentWebhookEvent.builder()
                .eventId(eventId)
                .eventType(eventType)
                .razorpayOrderId(paymentEntity != null
                        ? paymentEntity.optString("order_id", null)
                        : null)
                .razorpayPaymentId(paymentEntity != null
                        ? paymentEntity.optString("id", null)
                        : null)
                .status("RECEIVED")
                .payload(rawPayload)
                .receivedAt(LocalDateTime.now())
                .build();
        try {
            return webhookEventRepository.save(event);
        } catch (DataIntegrityViolationException ex) {
            return PaymentWebhookEvent.builder().status("DUPLICATE").build();
        }
    }

    private void updateWebhookEventStatus(
            PaymentWebhookEvent eventRecord,
            String status,
            String errorMessage) {
        if (webhookEventRepository == null || eventRecord == null
                || eventRecord.getId() == null) {
            return;
        }
        eventRecord.setStatus(status);
        eventRecord.setErrorMessage(errorMessage);
        eventRecord.setProcessedAt(LocalDateTime.now());
        webhookEventRepository.save(eventRecord);
    }

    private void validateAuthoritativePaymentDetails(
            Payment payment,
            String razorpayPaymentId) {
        RazorpayGateway.RazorpayPaymentDetails details =
                razorpayGateway.fetchPaymentDetails(razorpayPaymentId);
        if (details == null) {
            return;
        }
        if (!payment.getRazorpayOrderId().equals(details.orderId())) {
            throw new InvalidPaymentStateException(
                    "Razorpay payment does not belong to order: "
                            + payment.getRazorpayOrderId());
        }
        long expectedSubunits = payment.getAmount()
                .multiply(BigDecimal.valueOf(100))
                .longValueExact();
        if (details.amountInSubunits() != expectedSubunits) {
            throw new InvalidPaymentStateException(
                    "Razorpay payment amount mismatch");
        }
        if (payment.getCurrency() != null
                && !payment.getCurrency().equalsIgnoreCase(details.currency())) {
            throw new InvalidPaymentStateException(
                    "Razorpay payment currency mismatch");
        }
        if (!"captured".equalsIgnoreCase(details.status())
                && !"authorized".equalsIgnoreCase(details.status())) {
            throw new InvalidPaymentStateException(
                    "Razorpay payment is not captured or authorized: "
                            + details.status());
        }
    }

    private JSONObject extractEntity(JSONObject payloadObj, String key) {
        JSONObject wrapper = payloadObj.optJSONObject(key);
        return wrapper != null ? wrapper.optJSONObject("entity") : null;
    }

    private void notifyOrderServiceAndMarkSynced(
            Long paymentId,
            Long orderId,
            String paymentStatus) {
        try {
            orderClient.updateOrderPaymentStatus(
                    orderId,
                    paymentStatus,
                    internalServiceSecret);
            if (paymentId != null) {
                inTransaction(() -> {
                    repository.findById(paymentId).ifPresent(p -> {
                        p.setOrderSynced(true);
                        repository.save(p);
                    });
                    return null;
                });
            }
        } catch (Exception ex) {
            log.error("Failed to notify OrderService for orderId={} with status={}: {}",
                    orderId, paymentStatus, ex.getMessage());
        }
    }

    private void ensureCustomerOwnsPayment(Payment payment) {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && hasRole(authentication, "ROLE_CUSTOMER")) {
            if (payment.getUserId() != null) {
                if (!(authentication.getPrincipal() instanceof JwtUserDetails user)
                        || user.getUserId() == null
                        || !user.getUserId().equals(payment.getUserId())) {
                    throw new ResponseStatusException(
                            HttpStatus.FORBIDDEN,
                            "Customers can access only their own payments");
                }
            }
        }
    }

    private Long extractAuthenticatedUserId() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.getPrincipal() instanceof JwtUserDetails user) {
            return user.getUserId();
        }
        return null;
    }

    private String extractAuthenticatedUsername() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        return authentication != null ? authentication.getName() : "system";
    }

    private boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                        authority.getAuthority().equalsIgnoreCase(role));
    }

    private Payment findPayment(Long paymentId) {
        return repository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found with id: " + paymentId));
    }

    private String generateTransactionReference() {
        return "TXN-" + UUID.randomUUID()
                .toString()
                .substring(0, 8)
                .toUpperCase();
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            return UUID.randomUUID().toString();
        }
    }

    private PaymentResponse mapToResponse(Payment payment) {
        return PaymentResponse.builder()
                .paymentId(payment.getPaymentId())
                .orderId(payment.getOrderId())
                .userId(payment.getUserId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .paymentMethod(payment.getPaymentMethod())
                .status(payment.getStatus())
                .transactionReference(payment.getTransactionReference())
                .razorpayOrderId(payment.getRazorpayOrderId())
                .razorpayPaymentId(payment.getRazorpayPaymentId())
                .razorpayKeyId(razorpayGateway.getKeyId())
                .refundId(payment.getRefundId())
                .failureReason(payment.getFailureReason())
                .createdAt(payment.getCreatedAt())
                .updatedAt(payment.getUpdatedAt())
                .build();
    }

    private RefundResponse mapToRefundResponse(RefundRecord record) {
        return RefundResponse.builder()
                .refundRecordId(record.getRefundRecordId())
                .paymentId(record.getPaymentId())
                .orderId(record.getOrderId())
                .amount(record.getAmount())
                .currency(record.getCurrency())
                .status(record.getStatus())
                .razorpayRefundId(record.getRazorpayRefundId())
                .reason(record.getReason())
                .initiatedBy(record.getInitiatedBy())
                .createdAt(record.getCreatedAt())
                .updatedAt(record.getUpdatedAt())
                .build();
    }

    private <T> T inTransaction(Supplier<T> action) {
        if (transactionTemplate == null) {
            return action.get();
        }
        return transactionTemplate.execute(status -> action.get());
    }

    private record VerificationOutcome(
            PaymentResponse response,
            Long paymentId,
            Long orderId,
            String notifyStatus,
            boolean invalidSignature) {}

    private record OrderNotification(Long paymentId, Long orderId, String status) {}
}
