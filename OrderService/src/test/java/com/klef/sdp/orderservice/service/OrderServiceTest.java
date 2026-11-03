package com.klef.sdp.orderservice.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.klef.sdp.orderservice.client.PaymentClient;
import com.klef.sdp.orderservice.client.RestaurantClient;
import com.klef.sdp.orderservice.dto.CreateOrderRequest;
import com.klef.sdp.orderservice.dto.MenuItemValidationResponse;
import com.klef.sdp.orderservice.dto.OrderItemRequest;
import com.klef.sdp.orderservice.dto.OrderResponse;
import com.klef.sdp.orderservice.dto.PaymentRequest;
import com.klef.sdp.orderservice.dto.PaymentResponse;
import com.klef.sdp.orderservice.entity.Order;
import com.klef.sdp.orderservice.entity.OrderStatus;
import com.klef.sdp.orderservice.repository.OrderItemRepository;
import com.klef.sdp.orderservice.repository.OrderRepository;
import com.klef.sdp.orderservice.repository.OrderStatusHistoryRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private OrderStatusHistoryRepository orderStatusHistoryRepository;

    @Mock
    private RestaurantClient restaurantClient;

    @Mock
    private PaymentClient paymentClient;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orderRepository, orderItemRepository,
                orderStatusHistoryRepository, restaurantClient, paymentClient);

        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            if (order.getOrderId() == null) {
                order.setOrderId(100L);
            }
            return order;
        });
        when(orderItemRepository.findByOrderOrderId(100L)).thenReturn(List.of());
        when(paymentClient.createPayment(any(PaymentRequest.class)))
                .thenReturn(new PaymentResponse(1L, 100L,
                        BigDecimal.valueOf(250.0), "UPI", "SUCCESS", null, null));
    }

    @Test
    void singleItemOrderCalculatesAmountAndCallsPaymentService() {
        // Restaurant 2, Menu Item 1, Price 250, Quantity 1 -> Total 250
        when(restaurantClient.validateMenuItem(1L))
                .thenReturn(menuItem(1L, 2L, 250.0, true));

        OrderResponse response = orderService.createOrder(
                request(2L, new OrderItemRequest(1L, 1)));

        assertNotNull(response);
        ArgumentCaptor<PaymentRequest> paymentCaptor =
                ArgumentCaptor.forClass(PaymentRequest.class);
        verify(paymentClient).createPayment(paymentCaptor.capture());

        PaymentRequest captured = paymentCaptor.getValue();
        assertEquals(100L, captured.getOrderId());
        assertEquals("UPI", captured.getPaymentMethod());
        assertEquals(0, new BigDecimal("250.00").compareTo(captured.getAmount()));
        assertEquals(OrderStatus.PLACED, response.getStatus());
    }

    @Test
    void calculatesPaymentAmountFromRestaurantPrice() {
        // Restaurant 2, Menu Item 1, Price 250, Quantity 2 -> Total 500
        when(restaurantClient.validateMenuItem(1L))
                .thenReturn(menuItem(1L, 2L, 250.0, true));

        assertDoesNotThrow(() -> orderService.createOrder(
                request(2L, new OrderItemRequest(1L, 2))));

        ArgumentCaptor<PaymentRequest> payment =
                ArgumentCaptor.forClass(PaymentRequest.class);
        verify(paymentClient).createPayment(payment.capture());
        assertEquals(100L, payment.getValue().getOrderId());
        assertEquals("UPI", payment.getValue().getPaymentMethod());
        assertEquals(0, new BigDecimal("500.00")
                .compareTo(payment.getValue().getAmount()));
    }

    @Test
    void calculatesEachMultipleItemSubtotalFromRestaurantPrices() {
        when(restaurantClient.validateMenuItem(1L))
                .thenReturn(menuItem(1L, 1L, 250.0, true));
        when(restaurantClient.validateMenuItem(2L))
                .thenReturn(menuItem(2L, 1L, 220.0, true));

        assertDoesNotThrow(() -> orderService.createOrder(request(1L,
                new OrderItemRequest(1L, 2),
                new OrderItemRequest(2L, 1))));

        ArgumentCaptor<PaymentRequest> payment =
                ArgumentCaptor.forClass(PaymentRequest.class);
        verify(paymentClient).createPayment(payment.capture());
        assertEquals(0, new BigDecimal("720.00")
                .compareTo(payment.getValue().getAmount()));
    }

    @Test
    void paymentFailureUpdatesOrderStatusToPaymentFailed() {
        when(restaurantClient.validateMenuItem(1L))
                .thenReturn(menuItem(1L, 2L, 250.0, true));
        when(paymentClient.createPayment(any(PaymentRequest.class)))
                .thenReturn(new PaymentResponse(1L, 100L,
                        BigDecimal.valueOf(250.0), "UPI", "FAILED", null, null));

        OrderResponse response = orderService.createOrder(
                request(2L, new OrderItemRequest(1L, 1)));

        assertNotNull(response);
        assertEquals(OrderStatus.PAYMENT_FAILED, response.getStatus());
    }
    @Test
    void rejectsZeroQuantity() {
        when(restaurantClient.validateMenuItem(1L))
                .thenReturn(menuItem(1L, 1L, 250.0, true));

        assertThrows(IllegalArgumentException.class, () -> orderService
                .createOrder(request(1L, new OrderItemRequest(1L, 0))));

        verify(paymentClient, never()).createPayment(any(PaymentRequest.class));
    }

    @Test
    void rejectsMenuItemFromAnotherRestaurant() {
        when(restaurantClient.validateMenuItem(7L))
                .thenReturn(menuItem(7L, 3L, 250.0, true));

        assertThrows(IllegalArgumentException.class, () -> orderService
                .createOrder(request(1L, new OrderItemRequest(7L, 1))));

        verify(paymentClient, never()).createPayment(any(PaymentRequest.class));
    }

    @Test
    void rejectsUnavailableMenuItem() {
        when(restaurantClient.validateMenuItem(1L))
                .thenReturn(menuItem(1L, 1L, 250.0, false));

        assertThrows(IllegalArgumentException.class, () -> orderService
                .createOrder(request(1L, new OrderItemRequest(1L, 1))));

        verify(paymentClient, never()).createPayment(any(PaymentRequest.class));
    }
    @Test
    void rejectsZeroQuantity() {
        when(restaurantClient.validateMenuItem(1L))
                .thenReturn(menuItem(1L, 1L, 250.0, true));

        assertThrows(IllegalArgumentException.class, () -> orderService
                .createOrder(request(1L, new OrderItemRequest(1L, 0))));

        verify(paymentClient, never()).createPayment(any(PaymentRequest.class));
    }

    @Test
    void orderItemRequestDoesNotExposePrice() {
        assertFalse(List.of(OrderItemRequest.class.getDeclaredFields()).stream()
                .anyMatch(field -> field.getName().equals("price")));
    }
    

    private CreateOrderRequest request(Long restaurantId,
            OrderItemRequest... items) {
        return new CreateOrderRequest(2L, restaurantId, List.of(items), "UPI");
    }

    private MenuItemValidationResponse menuItem(Long itemId, Long restaurantId,
            Double price, Boolean available) {
        return new MenuItemValidationResponse(itemId, restaurantId, "Dish",
                price, available);
    }
}

