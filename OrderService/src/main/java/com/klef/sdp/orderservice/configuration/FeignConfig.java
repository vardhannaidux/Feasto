package com.klef.sdp.orderservice.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import feign.RequestInterceptor;

@Configuration
public class FeignConfig
{
    @Bean
    public RequestInterceptor bearerTokenInterceptor()
    {
        return template ->
        {
            ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder
                    .getRequestAttributes();

            if (attributes != null)
            {
                String authorization = attributes.getRequest()
                    .getHeader("Authorization");

                if (authorization != null
                    && authorization.startsWith("Bearer "))
                {
                    template.header("Authorization", authorization);
                }
            }
        };
    }
}
