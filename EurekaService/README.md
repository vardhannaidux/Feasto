# Eureka Server

## Purpose

Eureka Server is Feasto's service registry. It runs on port `8761` and is enabled by `@EnableEurekaServer`.

## Service discovery

The API Gateway and business services configure their Eureka default zone as `http://localhost:8761/eureka/` and register service names such as `restaurant-service`, `order-service`, and `payment-service`. OpenFeign in Order Service resolves `restaurant-service` and `payment-service` through this registry.

This project configures Eureka as a registry (`register-with-eureka=false` and `fetch-registry=false` for the server). This README does not claim additional load-balancing behavior beyond the configured clients and gateway routes.

## Run

Start this service first with Java 21:

```powershell
.\mvnw.cmd spring-boot:run
```

Then start the other services so they can register with it.
