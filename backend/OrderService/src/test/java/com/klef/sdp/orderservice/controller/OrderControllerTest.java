package com.klef.sdp.orderservice.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.klef.sdp.orderservice.dto.OrderResponse;
import com.klef.sdp.orderservice.entity.OrderStatus;
import com.klef.sdp.orderservice.service.OrderService;

@ExtendWith(MockitoExtension.class)
class OrderControllerTest {

    @Mock
    private OrderService orderService;

    private OrderController controller;

    @BeforeEach
    void setUp() {
        controller = new OrderController(orderService);
        ReflectionTestUtils.setField(
                controller, "internalServiceSecret", "test-internal-secret");
    }

    @Test
    void updatePaymentStatusAcceptsValidInternalSecret() {
        OrderResponse expected = OrderResponse.builder()
                .orderId(100L)
                .status(OrderStatus.CONFIRMED)
                .build();
        when(orderService.updateOrderPaymentStatus(100L, "SUCCESS"))
                .thenReturn(expected);

        ResponseEntity<OrderResponse> response = controller.updatePaymentStatus(
                100L, "SUCCESS", "test-internal-secret");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(OrderStatus.CONFIRMED, response.getBody().getStatus());
        verify(orderService).updateOrderPaymentStatus(100L, "SUCCESS");
    }

    @Test
    void updatePaymentStatusRejectsMissingOrInvalidInternalSecret() {
        ResponseStatusException missing = assertThrows(
                ResponseStatusException.class,
                () -> controller.updatePaymentStatus(100L, "SUCCESS", null));
        assertEquals(HttpStatus.UNAUTHORIZED, missing.getStatusCode());

        ResponseStatusException invalid = assertThrows(
                ResponseStatusException.class,
                () -> controller.updatePaymentStatus(100L, "SUCCESS", "wrong-secret"));
        assertEquals(HttpStatus.UNAUTHORIZED, invalid.getStatusCode());

        verifyNoInteractions(orderService);
    }
}

