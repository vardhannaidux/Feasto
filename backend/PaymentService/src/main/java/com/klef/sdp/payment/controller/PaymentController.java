package com.klef.sdp.payment.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.klef.sdp.payment.dto.PaymentFailureRequest;
import com.klef.sdp.payment.dto.PaymentRequest;
import com.klef.sdp.payment.dto.PaymentResponse;
import com.klef.sdp.payment.dto.RazorpayVerificationRequest;
import com.klef.sdp.payment.dto.RefundRequest;
import com.klef.sdp.payment.dto.RefundResponse;
import com.klef.sdp.payment.dto.WebhookResponse;
import com.klef.sdp.payment.service.PaymentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/payment")
@Tag(name = "Payment", description = "Razorpay payment processing, webhooks, and refund APIs")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping("/create")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Create payment & Razorpay order")
    public ResponseEntity<PaymentResponse> create(
            @RequestBody @Valid PaymentRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(service.create(request));
    }

    @PostMapping("/initiate")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Initiate or retry Razorpay payment for an order")
    public ResponseEntity<PaymentResponse> initiate(
            @RequestBody @Valid PaymentRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(service.create(request));
    }

    @PostMapping("/verify")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Verify Razorpay payment signature and confirm order")
    public ResponseEntity<PaymentResponse> verify(
            @RequestBody @Valid RazorpayVerificationRequest request) {
        return ResponseEntity.ok(service.verifyPayment(request));
    }

    @PostMapping("/fail")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Record a failed payment attempt")
    public ResponseEntity<PaymentResponse> recordFailure(
            @RequestBody PaymentFailureRequest request) {
        return ResponseEntity.ok(service.recordFailure(request));
    }

    @PostMapping("/webhook")
    @Operation(summary = "Handle Razorpay server-to-server webhook events")
    public ResponseEntity<WebhookResponse> webhook(
            @RequestBody String payload,
            @RequestHeader(value = "X-Razorpay-Signature", required = false)
            String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false)
            String eventId) {
        return ResponseEntity.ok(
                service.handleWebhook(payload, signature, eventId));
    }

    @GetMapping("/all")
    @PreAuthorize("hasAnyRole('REGIONAL_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "List all payments (Manager / Super Admin)")
    public ResponseEntity<List<PaymentResponse>> getAll() {
        return ResponseEntity.ok(service.getAllPayments());
    }

    @GetMapping("/{paymentId}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'REGIONAL_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Get payment details by payment ID")
    public ResponseEntity<PaymentResponse> getById(
            @PathVariable Long paymentId) {
        return ResponseEntity.ok(service.getById(paymentId));
    }

    @GetMapping("/order/{orderId}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'REGIONAL_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Get all payments associated with a Feasto order ID")
    public ResponseEntity<List<PaymentResponse>> getByOrderId(
            @PathVariable Long orderId) {
        return ResponseEntity.ok(service.getByOrderId(orderId));
    }

    @GetMapping("/razorpay-order/{razorpayOrderId}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'REGIONAL_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Get payment details by Razorpay order ID")
    public ResponseEntity<PaymentResponse> getByRazorpayOrderId(
            @PathVariable String razorpayOrderId) {
        return ResponseEntity.ok(service.getByRazorpayOrderId(razorpayOrderId));
    }

    @PostMapping("/{paymentId}/refund")
    @PreAuthorize("hasAnyRole('REGIONAL_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Initiate a full or partial refund via Razorpay")
    public ResponseEntity<RefundResponse> refund(
            @PathVariable Long paymentId,
            @RequestBody(required = false) @Valid RefundRequest request) {
        return ResponseEntity.ok(service.refund(paymentId, request));
    }

    @GetMapping("/{paymentId}/refunds")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'REGIONAL_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Get refund records for a payment ID")
    public ResponseEntity<List<RefundResponse>> getRefundsByPaymentId(
            @PathVariable Long paymentId) {
        return ResponseEntity.ok(service.getRefundsByPaymentId(paymentId));
    }

    @GetMapping("/order/{orderId}/refunds")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'REGIONAL_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Get refund records for a Feasto order ID")
    public ResponseEntity<List<RefundResponse>> getRefundsByOrderId(
            @PathVariable Long orderId) {
        return ResponseEntity.ok(service.getRefundsByOrderId(orderId));
    }
}
