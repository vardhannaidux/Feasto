package com.klef.sdp.orderservice.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.klef.sdp.orderservice.dto.CreateOrderRequest;
import com.klef.sdp.orderservice.dto.OrderResponse;
import com.klef.sdp.orderservice.dto.OrderTrackingResponse;
import com.klef.sdp.orderservice.entity.OrderStatus;
import com.klef.sdp.orderservice.service.OrderService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @Value("${internal.service.secret:feasto-internal-secret-change-me}")
    private String internalServiceSecret;

    // Create Order
    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<OrderResponse> createOrder( @Valid @RequestBody CreateOrderRequest request) {
        OrderResponse order = orderService.createOrder(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(order);
    }

    // Get Order by ID
    @GetMapping("/{orderId}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'REGIONAL_MANAGER', 'SUPER_ADMIN')")
    public ResponseEntity<OrderResponse> getOrderById(
            @PathVariable Long orderId) {

        return ResponseEntity.ok(orderService.getOrderById(orderId));
    }

    // Get orders of a user
    @GetMapping("/user/{userId}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'REGIONAL_MANAGER', 'SUPER_ADMIN')")
    public ResponseEntity<List<OrderResponse>> getOrdersByUserId(
            @PathVariable Long userId) {

        return ResponseEntity.ok(
                orderService.getOrdersByUserId(userId)
        );
    }

    // Get orders of a restaurant
    @GetMapping("/restaurant/{restaurantId}")
    @PreAuthorize("hasAnyRole('REGIONAL_MANAGER', 'SUPER_ADMIN')")
    public ResponseEntity<List<OrderResponse>> getOrdersByRestaurantId(
            @PathVariable Long restaurantId) {

        return ResponseEntity.ok(
                orderService.getOrdersByRestaurantId(restaurantId)
        );
    }

    // Get orders by status
    @GetMapping("/status/{status}")
    @PreAuthorize("hasAnyRole('REGIONAL_MANAGER', 'SUPER_ADMIN')")
    public ResponseEntity<List<OrderResponse>> getOrdersByStatus(
            @PathVariable OrderStatus status) {

        return ResponseEntity.ok(
                orderService.getOrdersByStatus(status)
        );
    }

    // Update order status
    @PatchMapping("/{orderId}/status")
    @PreAuthorize("hasAnyRole('REGIONAL_MANAGER', 'SUPER_ADMIN')")
    public ResponseEntity<OrderResponse> updateOrderStatus(
            @PathVariable Long orderId,
            @RequestParam OrderStatus status) {

        return ResponseEntity.ok(
                orderService.updateOrderStatus(orderId, status)
        );
    }

    // Cancel order
    @PatchMapping("/{orderId}/cancel")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<OrderResponse> cancelOrder(
            @PathVariable Long orderId) {

        return ResponseEntity.ok(
                orderService.cancelOrder(orderId)
        );
    }

    // Get order tracking
    @GetMapping("/{orderId}/tracking")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'REGIONAL_MANAGER', 'SUPER_ADMIN')")
    public ResponseEntity<List<OrderTrackingResponse>> getOrderTracking(
            @PathVariable Long orderId) {

        return ResponseEntity.ok(orderService.getOrderTracking(orderId));
    }

    // Internal payment status callback from PaymentService
    @PostMapping("/{orderId}/payment-status")
    public ResponseEntity<OrderResponse> updatePaymentStatus(
            @PathVariable Long orderId,
            @RequestParam String status,
            @RequestHeader(value = "X-Internal-Secret", required = false)
            String secret) {

        if (secret == null || !MessageDigest.isEqual(
                secret.getBytes(StandardCharsets.UTF_8),
                internalServiceSecret.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid internal service secret");
        }

        return ResponseEntity.ok(
                orderService.updateOrderPaymentStatus(orderId, status));
    }
}