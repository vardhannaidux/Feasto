# Feasto

## Project overview

Feasto is a multi-restaurant ordering system split into independently deployable Spring Boot services. It separates identities, restaurant and menu ownership, order lifecycle, payment recording, request routing, and service discovery.

## Problem statement

A multi-restaurant platform must let its services evolve independently without allowing one service to directly read another service's data. Feasto addresses the engineering problem of coordinating user management, restaurant/menu management, ordering, and payments through service discovery and service-to-service APIs while preserving ownership boundaries.

## Objectives

- Keep user, restaurant/menu, order, and payment data in their owning services.
- Route external requests through one gateway and resolve services through Eureka.
- Validate an order against the restaurant that owns the menu item.
- Calculate every order amount on the server using the current menu price.

## Architecture

```text
Client -> API Gateway -> User Service
                      -> Restaurant Service
                      -> Order Service -> Restaurant Service (Feign validation)
                                       -> Payment Service (Feign payment)
All services <-> Eureka Server
```

## Service responsibilities

| Service | Responsibility | Database |
| --- | --- | --- |
| User Service | Registration, login, user profiles, roles, regional access rules | User Service PostgreSQL database |
| Restaurant Service | Restaurants, menus, food search, availability, menu validation | Restaurant Service PostgreSQL database |
| Order Service | Order creation, item snapshots, status and tracking | Order Service PostgreSQL database |
| Payment Service | Payment records and lookup by payment or order | Payment Service PostgreSQL database |
| API Gateway | External route entry point | None |
| Eureka Server | Service registry | None configured |

## Database ownership

Each business service owns its own PostgreSQL data. Services communicate by HTTP APIs; they do not access another service's database directly.

## Inter-service communication and order workflow

Order Service uses OpenFeign service names resolved by Eureka. During `POST /orders`, it validates every item through Restaurant Service's `GET /menu-item/{menuItemId}/validate`, receives the current menu price and availability, calculates the order total, stores item-price snapshots, and sends that server-calculated amount to Payment Service.

```text
Customer -> Gateway -> Order Service -> Restaurant validation/price
                                      -> save order -> Payment Service
                                      -> update order status from payment result
```

## Important business rule

The customer selects a menu item and quantity, but never supplies the authoritative food price. Restaurant Service is the source of truth for current menu price, ownership, and availability. Order Service stores the returned price as a historical snapshot so later menu changes do not alter completed orders.

## Security

All business services use the JWT issued by User Service for stateless authentication. Send it on protected requests as:

```text
Authorization: Bearer <JWT_TOKEN>
```

Restaurant, Order, and Payment Services validate the same signing secret and reject missing, invalid, or expired tokens with HTTP 401. Role checks use `CUSTOMER`, `REGIONAL_MANAGER`, and `SUPER_ADMIN`; customer order access is restricted to the `userId` in the JWT, while payment lookups are privileged to avoid identifier-based data disclosure. Order Service forwards the bearer token on its existing Restaurant and Payment OpenFeign calls.

## API documentation

The services include Springdoc OpenAPI dependencies. Their Swagger UI is available at each running service's `/swagger-ui/index.html` path. The order-create schema exposes `itemId` and `quantity`, not a client price.

## Testing

Order Service contains JUnit/Mockito tests for authoritative-price calculations, multiple items, restaurant ownership rejection, unavailable-item rejection, and absence of `price` from the request DTO. Existing test sources are present in the other services.

## Technology stack

Java 21, Spring Boot, Spring Data JPA, PostgreSQL, Spring Cloud Netflix Eureka, OpenFeign, Spring Cloud Gateway, Springdoc OpenAPI, Lombok, JWT and Spring Security (User Service).

## Project structure

```text
Feasto/
  UserService/  RestaurantService/  OrderService/  PaymentService/
  APIGateway/   EurekaService/
```

## How to run

Configure the PostgreSQL connection values in each business service's `src/main/resources/application.properties`. With Java 21 installed, start Eureka first and then the business services and gateway from their corresponding directories:

```powershell
.\mvnw.cmd spring-boot:run
```

Configured ports are Eureka `8761`, Gateway `8080`, User `8081`, Restaurant `8082`, Order `8083`, and Payment `8084`.

## Team
- 2400030388 — Akshith Pola
- 2400030016 — Jayana Anjani Pavan Vardhan Naidu
- 2400031969 — Y. Pavan Kalyan

## Mentor

J. Surya Kiran Sir
