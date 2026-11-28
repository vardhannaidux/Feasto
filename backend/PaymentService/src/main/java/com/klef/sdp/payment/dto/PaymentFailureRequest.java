package com.klef.sdp.payment.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PaymentFailureRequest {

    private Long paymentId;

    private String razorpayOrderId;

    private String reason;
}

