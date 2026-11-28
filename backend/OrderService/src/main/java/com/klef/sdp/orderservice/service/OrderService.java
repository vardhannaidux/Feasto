package com.klef.sdp.orderservice.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import com.klef.sdp.orderservice.dto.CreateOrderRequest;
import com.klef.sdp.orderservice.dto.OrderItemRequest;
import com.klef.sdp.orderservice.dto.OrderItemResponse;
import com.klef.sdp.orderservice.dto.OrderResponse;
import com.klef.sdp.orderservice.dto.OrderTrackingResponse;
import com.klef.sdp.orderservice.dto.MenuItemValidationResponse;
import com.klef.sdp.orderservice.dto.PaymentRequest;
import com.klef.sdp.orderservice.dto.PaymentResponse;
import com.klef.sdp.orderservice.client.RestaurantClient;
import com.klef.sdp.orderservice.client.PaymentClient;
import com.klef.sdp.orderservice.entity.Order;
import com.klef.sdp.orderservice.entity.OrderItem;
import com.klef.sdp.orderservice.entity.OrderStatus;
import com.klef.sdp.orderservice.entity.OrderStatusHistory;
import com.klef.sdp.orderservice.exception.InvalidOrderStatusException;
import com.klef.sdp.orderservice.exception.OrderCancellationException;
import com.klef.sdp.orderservice.exception.OrderNotFoundException;
import com.klef.sdp.orderservice.repository.OrderItemRepository;
import com.klef.sdp.orderservice.repository.OrderRepository;
import com.klef.sdp.orderservice.repository.OrderStatusHistoryRepository;
import com.klef.sdp.orderservice.security.JwtUserDetails;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository orderStatusHistoryRepository;
    private final RestaurantClient restaurantClient;
    private final PaymentClient paymentClient;

    // create order method
    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {

        ensureCustomerOwnsUserId(request.getUserId());

        BigDecimal totalAmount = BigDecimal.ZERO;

        Order order = Order.builder()
                .userId(request.getUserId())
                .restaurantId(request.getRestaurantId())
                .totalAmount(totalAmount)
                .status(OrderStatus.PLACED)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        order = orderRepository.save(order);

        for (OrderItemRequest itemRequest : request.getItems()) {

            // Validate quantity
            if (itemRequest.getQuantity() <= 0) {
                throw new IllegalArgumentException(
                        "Quantity must be greater than zero");
            }

            // Validate menu item
            MenuItemValidationResponse menuItem = restaurantClient
                    .validateMenuItem(itemRequest.getItemId());

            if (!request.getRestaurantId().equals(
                menuItem.getRestaurantId())) {
         throw new IllegalArgumentException("Menu item does not belong to the selected restaurant");
            }

            if (!Boolean.TRUE.equals(menuItem.getAvailable())) {
                throw new IllegalArgumentException("Menu item is not available: "
                                + menuItem.getName());
            }

            BigDecimal currentPrice = BigDecimal.valueOf(
                    menuItem.getPrice());

            BigDecimal subtotal = currentPrice
                    .multiply(BigDecimal.valueOf(itemRequest.getQuantity()));

            OrderItem orderItem = OrderItem.builder()
                    .order(order)
                    .itemId(itemRequest.getItemId())
                    .quantity(itemRequest.getQuantity())
                    .price(currentPrice)
                    .subtotal(subtotal)
                    .build();

            orderItemRepository.save(orderItem);

            totalAmount = totalAmount.add(subtotal);
        }

        order.setTotalAmount(totalAmount);
        order.setUpdatedAt(LocalDateTime.now());

        order = orderRepository.save(order);

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(order)
                .status(OrderStatus.PLACED)
                .changedAt(LocalDateTime.now())
                .build();

        orderStatusHistoryRepository.save(history);

        PaymentResponse payment = paymentClient.createPayment(
                new PaymentRequest(order.getOrderId(), totalAmount,
                        request.getPaymentMethod()));

        if ("FAILED".equalsIgnoreCase(payment.getStatus())) {
            order.setStatus(OrderStatus.PAYMENT_FAILED);
            order.setUpdatedAt(LocalDateTime.now());
            order = orderRepository.save(order);

            orderStatusHistoryRepository.save(OrderStatusHistory.builder()
                    .order(order)
                    .status(OrderStatus.PAYMENT_FAILED)
                    .changedAt(LocalDateTime.now())
                    .build());
        }

        return toOrderResponse(order);
    }

    // get order by Id
    public OrderResponse getOrderById(Long orderId) {

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new OrderNotFoundException("Order not found: " + orderId));

        ensureCanAccessOrder(order);
        return toOrderResponse(order);
    }

    // get order by user id
    public List<OrderResponse> getOrdersByUserId(Long userId) {

        ensureCustomerOwnsUserId(userId);
        return orderRepository.findByUserId(userId)
                .stream()
                .map(this::toOrderResponse)
                .toList();
    }

    // get order by restaurant id
    public List<OrderResponse> getOrdersByRestaurantId(Long restaurantId) {

        return orderRepository.findByRestaurantId(restaurantId)
                .stream()
                .map(this::toOrderResponse)
                .toList();
    }

    // get orders by status
    public List<OrderResponse> getOrdersByStatus(OrderStatus status) {

        return orderRepository.findByStatus(status)
                .stream()
                .map(this::toOrderResponse)
                .toList();
    }

    // get orders by tracking
    public List<OrderTrackingResponse> getOrderTracking(Long orderId) {

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new OrderNotFoundException("Order not found: " + orderId));
        ensureCanAccessOrder(order);

        return orderStatusHistoryRepository
                .findByOrderOrderIdOrderByChangedAtAsc(orderId)
                .stream()
                .map(history -> OrderTrackingResponse.builder()
                        .historyId(history.getHistoryId())
                        .status(history.getStatus())
                        .changedAt(history.getChangedAt())
                        .build())
                .toList();
    }

    // update the order by changing the status of order
    @Transactional
    public OrderResponse updateOrderStatus(
            Long orderId,
            OrderStatus newStatus) {

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new OrderNotFoundException("Order not found: " + orderId));

        ensureManagerOrAdmin();

        OrderStatus currentStatus = order.getStatus();

        if (!isValidTransition(currentStatus, newStatus)) {
            throw new InvalidOrderStatusException(
                    "Invalid status transition from "
                            + currentStatus + " to " + newStatus);
        }

        order.setStatus(newStatus);
        order.setUpdatedAt(LocalDateTime.now());

        Order savedOrder = orderRepository.save(order);

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(savedOrder)
                .status(newStatus)
                .changedAt(LocalDateTime.now())
                .build();

        orderStatusHistoryRepository.save(history);

        return toOrderResponse(savedOrder);
    }

    @Transactional
    public OrderResponse updateOrderPaymentStatus(
            Long orderId,
            String paymentStatus) {

        if (orderId == null || orderId <= 0) {
            throw new IllegalArgumentException("Invalid order ID: " + orderId);
        }

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new OrderNotFoundException("Order not found: " + orderId));

        OrderStatus targetStatus;
        if ("SUCCESS".equalsIgnoreCase(paymentStatus)) {
            targetStatus = OrderStatus.CONFIRMED;
        } else if ("FAILED".equalsIgnoreCase(paymentStatus)) {
            targetStatus = OrderStatus.PAYMENT_FAILED;
        } else {
            throw new IllegalArgumentException(
                    "Unsupported payment status: " + paymentStatus);
        }

        if (order.getStatus() == targetStatus) {
            return toOrderResponse(order);
        }

        boolean allowed = (order.getStatus() == OrderStatus.PLACED)
                || (order.getStatus() == OrderStatus.PAYMENT_FAILED
                        && targetStatus == OrderStatus.CONFIRMED);

        if (!allowed) {
            throw new InvalidOrderStatusException(
                    "Cannot apply payment status " + paymentStatus
                            + " to order in status " + order.getStatus());
        }

        order.setStatus(targetStatus);
        order.setUpdatedAt(LocalDateTime.now());
        Order savedOrder = orderRepository.save(order);

        orderStatusHistoryRepository.save(OrderStatusHistory.builder()
                .order(savedOrder)
                .status(targetStatus)
                .changedAt(LocalDateTime.now())
                .build());

        return toOrderResponse(savedOrder);
    }

    // validate the order status transition
    private boolean isValidTransition(
            OrderStatus currentStatus,
            OrderStatus newStatus) {

        return switch (currentStatus) {

            case PLACED ->
                    newStatus == OrderStatus.CONFIRMED
                    || newStatus == OrderStatus.CANCELLED;

            case CONFIRMED ->
                    newStatus == OrderStatus.PREPARING
                    || newStatus == OrderStatus.CANCELLED;

            case PREPARING ->
                    newStatus == OrderStatus.READY_FOR_PICKUP;

            case READY_FOR_PICKUP ->
                    newStatus == OrderStatus.OUT_FOR_DELIVERY;

            case OUT_FOR_DELIVERY ->
                    newStatus == OrderStatus.DELIVERED;

            case DELIVERED, CANCELLED, PAYMENT_FAILED ->
                    false;
        };
    }

    // cancel the transaction
    @Transactional
    public OrderResponse cancelOrder(Long orderId) {

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new OrderNotFoundException("Order not found: " + orderId));

        ensureCanAccessOrder(order);

        if (order.getStatus() != OrderStatus.PLACED
                && order.getStatus() != OrderStatus.CONFIRMED) {

            throw new OrderCancellationException(
                    "Order cannot be cancelled in status: "
                            + order.getStatus());
        }

        order.setStatus(OrderStatus.CANCELLED);
        order.setUpdatedAt(LocalDateTime.now());

        Order savedOrder = orderRepository.save(order);

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(savedOrder)
                .status(OrderStatus.CANCELLED)
                .changedAt(LocalDateTime.now())
                .build();

        orderStatusHistoryRepository.save(history);

        return toOrderResponse(savedOrder);
    }

    private void ensureCustomerOwnsUserId(Long userId)
    {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication != null
                && hasRole(authentication, "ROLE_CUSTOMER")) {
            if (!(authentication.getPrincipal() instanceof JwtUserDetails user)
                    || user.getUserId() == null
                    || !user.getUserId().equals(userId)) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Customers can access only their own orders");
            }
        }
    }

    private void ensureCanAccessOrder(Order order)
    {
        ensureCustomerOwnsUserId(order.getUserId());
    }

    private void ensureManagerOrAdmin()
    {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication != null
                && !hasRole(authentication, "ROLE_REGIONAL_MANAGER")
                && !hasRole(authentication, "ROLE_SUPER_ADMIN")) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only managers and administrators can update orders");
        }
    }

    private boolean hasRole(
            Authentication authentication,
            String role) {
        return authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                        authority.getAuthority().equalsIgnoreCase(role));
    }

    // convert order entity into order response DTO
    private OrderResponse toOrderResponse(Order order) {

        List<OrderItem> items =
                orderItemRepository.findByOrderOrderId(order.getOrderId());

        List<OrderItemResponse> itemResponses = items.stream()
                .map(item -> OrderItemResponse.builder()
                        .orderItemId(item.getOrderItemId())
                        .itemId(item.getItemId())
                        .quantity(item.getQuantity())
                        .price(item.getPrice())
                        .subtotal(item.getSubtotal())
                        .build())
                .toList();

        return OrderResponse.builder()
                .orderId(order.getOrderId())
                .userId(order.getUserId())
                .restaurantId(order.getRestaurantId())
                .totalAmount(order.getTotalAmount())
                .status(order.getStatus())
                .items(itemResponses)
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .build();
    }
}
