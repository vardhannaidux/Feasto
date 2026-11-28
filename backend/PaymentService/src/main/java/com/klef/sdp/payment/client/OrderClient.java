package com.klef.sdp.payment.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "order-service")
public interface OrderClient {

    @RequestMapping(method = RequestMethod.POST, value = "/orders/{orderId}/payment-status")
    void updateOrderPaymentStatus(
            @PathVariable("orderId") Long orderId,
            @RequestParam("status") String status,
            @RequestHeader("X-Internal-Secret") String internalSecret);
}

