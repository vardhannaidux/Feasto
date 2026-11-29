# Feasto System Architecture

## Overview

Feasto is structured as six Spring Boot microservices communicating over HTTP/REST and Spring Cloud OpenFeign, backed by Eureka service discovery and PostgreSQL persistence.

## Service Topology

1. **EurekaService (`8761`)**: Central service registry (`eureka-service`).
2. **APIGateway (`8080`)**: Spring Cloud Gateway (WebFlux) routing external traffic to `lb://user-service`, `lb://restaurant-service`, `lb://order-service`, and `lb://payment-service`.
3. **UserService (`8081`)**: Identity provider (`User`, `Role`), BCrypt password storage, JWT token generation, and user management.
4. **RestaurantService (`8082`)**: Owns `Restaurant` and `MenuItem` entities and exposes authoritative item validation (`GET /menu-item/{menuItemId}/validate`).
5. **OrderService (`8083`)**: Owns `Order`, `OrderItem`, and `OrderStatusHistory`. Calls `RestaurantService` to validate items/prices and `PaymentService` to create payment intents.
6. **PaymentService (`8084`)**: Owns `Payment`, `PaymentWebhookEvent`, and `RefundRecord`. Integrates with Razorpay (`RazorpayGatewayImpl`) and notifies `OrderService` via `POST /orders/{orderId}/payment-status`.

## Network & Deployment Isolation

In Docker Compose (`feasto-net` bridge network), only `eureka-service` (`8761`) and `api-gateway` (`8080`) publish host ports. All domain microservices (`user-service`, `restaurant-service`, `order-service`, `payment-service`) are reachable only inside `feasto-net`.

