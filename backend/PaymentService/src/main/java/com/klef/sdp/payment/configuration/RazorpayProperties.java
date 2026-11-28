package com.klef.sdp.payment.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import lombok.Getter;
import lombok.Setter;

@Configuration
@ConfigurationProperties(prefix = "razorpay")
@Getter
@Setter
public class RazorpayProperties {

    private Key key = new Key();
    private Webhook webhook = new Webhook();
    private String currency = "INR";

    @Getter
    @Setter
    public static class Key {
        private String id = "";
        private String secret = "";
    }

    @Getter
    @Setter
    public static class Webhook {
        private String secret = "";
    }
}

