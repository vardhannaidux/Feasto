package com.klef.sdp.payment.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import com.klef.sdp.payment.dto.PaymentRequest;
import com.klef.sdp.payment.dto.PaymentResponse;
import com.klef.sdp.payment.entity.PaymentMethod;
import com.klef.sdp.payment.entity.PaymentStatus;
import com.klef.sdp.payment.service.PaymentService;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.executable.ExecutableValidator;

@ExtendWith(MockitoExtension.class)
class PaymentControllerValidationTest {

    @Mock
    private PaymentService service;

    private PaymentController controller;

    private Validator validator;
    private ExecutableValidator executableValidator;

    @BeforeEach
    void setUp() {
        controller = new PaymentController(service);
        validator = Validation.buildDefaultValidatorFactory().getValidator();
        executableValidator = validator.forExecutables();
    }

    @Test
    void paymentRequestRejectsNonPositiveOrderId() {
        PaymentRequest request = new PaymentRequest(
                0L,
                BigDecimal.valueOf(250.0),
                PaymentMethod.UPI
        );

        Set<ConstraintViolation<PaymentRequest>> violations =
                validator.validate(request);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream()
                .anyMatch(v -> "Order ID must be greater than zero"
                        .equals(v.getMessage())));
    }

    @Test
    void paymentRequestWithPositiveOrderIdRemainsValid() {
        PaymentRequest request = new PaymentRequest(
                100L,
                BigDecimal.valueOf(250.0),
                PaymentMethod.UPI
        );

        Set<ConstraintViolation<PaymentRequest>> violations =
                validator.validate(request);

        assertTrue(violations.isEmpty());
    }

    @Test
    void getByOrderIdRejectsNonPositiveValue() throws Exception {
        Method method = PaymentController.class.getMethod(
                "getByOrderId",
                Long.class
        );

        Set<ConstraintViolation<PaymentController>> violations =
                executableValidator.validateParameters(
                        controller,
                        method,
                        new Object[]{0L}
                );

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream()
                .anyMatch(v -> "Order ID must be greater than zero"
                        .equals(v.getMessage())));
    }

    @Test
    void getByOrderIdWithPositiveValueStillWorks() {
        PaymentResponse response = PaymentResponse.builder()
                .paymentId(1L)
                .orderId(100L)
                .amount(BigDecimal.valueOf(250.0))
                .paymentMethod(PaymentMethod.UPI)
                .status(PaymentStatus.PENDING)
                .transactionReference("TXN-12345678")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(service.getByOrderId(100L)).thenReturn(List.of(response));

        ResponseEntity<List<PaymentResponse>> result =
                controller.getByOrderId(100L);

        assertEquals(200, result.getStatusCode().value());
        assertEquals(1, result.getBody().size());
        assertEquals(100L, result.getBody().get(0).getOrderId());

        verify(service).getByOrderId(100L);
    }
}
