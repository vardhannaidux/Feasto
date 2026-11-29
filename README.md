# Feasto — Backend Microservices Platform

## 1. Project Overview

Feasto is a multi-restaurant food ordering backend built as six independently deployable Spring Boot microservices. It separates identity management, restaurant and menu ownership, order lifecycle orchestration, payment processing, API gateway routing, and service discovery behind clean HTTP/REST and OpenFeign service boundaries.

## 2. Problem Statement

A multi-restaurant ordering platform must allow each domain (users, restaurants/menus, orders, payments) to evolve and scale independently without allowing one service to read another service's database directly. Feasto solves this by enforcing strict service-level data ownership, validating every menu item and price server-side via OpenFeign, securing inter-service and client calls with stateless JWT and internal service headers, and synchronizing payment outcomes reliably with Razorpay.

## 3. Backend Architecture

```text
                        +------------------------+
                        |     Eureka Server      |
                        |      (Port 8761)       |
                        +-----------+------------+
                                    ^
          +-------------------------+-------------------------+
          |                         |                         |
          v                         v                         v
+-------------------+     +-------------------+     +-------------------+
|   API Gateway     |     |   User Service    |     | Restaurant Service|
|   (Port 8080)     |     |   (Port 8081)     |     |   (Port 8082)     |
+---------+---------+     +-------------------+     +---------+---------+
          |                                                   ^
          +-----------------------+                           | OpenFeign
                                  v                           |
                        +-------------------+                 |
                        |   Order Service   |-----------------+
                        |   (Port 8083)     |
                        +---------+---------+
                                  |
                                  | OpenFeign (bidirectional sync)
                                  v
                        +-------------------+     +-------------------+
                        |  Payment Service  |---->|   Razorpay API    |
                        |   (Port 8084)     |     | (Orders/Refunds/  |
                        +-------------------+     |     Webhooks)     |
                                                  +-------------------+
```

## 4. Microservices Responsibilities

| Service | Port | Responsibility | Documentation |
| --- | --- | --- | --- |
| **EurekaService** | `8761` | Service registry and health/discovery server | — |
| **APIGateway** | `8080` | External Spring Cloud Gateway entry point routing `/auth/**`, `/users/**`, `/user/**`, `/restaurant/**`, `/menu-item/**`, `/orders/**`, `/payment/**`, `/payments/**` | [API Docs](documentation/API_DOCUMENTATION.md) |
| **UserService** | `8081` | Registration, login, JWT issuance, user profiles, role-based & regional access | [Security](documentation/SECURITY.md) |
| **RestaurantService** | `8082` | Restaurant CRUD, menu items, search, availability toggle, authoritative price validation | [API Docs](documentation/API_DOCUMENTATION.md) |
| **OrderService** | `8083` | Order placement, server-side price snapshot, status tracking, cancellation, payment status sync | [Database Schema](documentation/DATABASE_SCHEMA.md) |
| **PaymentService** | `8084` | Razorpay order creation, HMAC-SHA256 signature verification, webhook ingestion, refunds, audit trail | [API Docs](documentation/API_DOCUMENTATION.md) |

## 5. Technology Stack

- **Language & Runtime**: Java 21, Spring Boot
- **Service Discovery & Routing**: Spring Cloud Netflix Eureka, Spring Cloud Gateway (WebFlux)
- **Inter-Service Communication**: Spring Cloud OpenFeign
- **Security**: Spring Security, Stateless JWT (`jjwt`), BCrypt password hashing, internal service secret header (`X-Internal-Service-Secret`)
- **Database & Migrations**: PostgreSQL (Supabase PostgreSQL in production), Spring Data JPA / Hibernate, Flyway (PaymentService)
- **Payments**: Razorpay Java SDK (`com.razorpay:razorpay-java`)
- **API Documentation**: Springdoc OpenAPI (`/swagger-ui/index.html`, `/v3/api-docs`)
- **Testing**: JUnit 5, Mockito, Spring Boot Test (`MockMvc`)
- **Containerization**: Docker multi-stage builds (`maven:3.9.9-eclipse-temurin-21` + `eclipse-temurin:21-jdk`), Docker Compose

## 6. Eureka Service Discovery

All business services and the API Gateway register with `EurekaService` (`8761`). Services resolve one another by logical service ID (`user-service`, `restaurant-service`, `order-service`, `payment-service`) rather than hardcoded hostnames, using `lb://` URIs in `APIGateway` and `@FeignClient` names in `OrderService` and `PaymentService`.

## 7. API Gateway

`APIGateway` (`8080`) exposes a single external entry point and routes requests to downstream services discovered via Eureka:
- `/users/**`, `/user/**`, `/auth/**` → `lb://user-service`
- `/restaurant/**`, `/menu-item/**` → `lb://restaurant-service`
- `/orders/**` → `lb://order-service`
- `/payment/**`, `/payments/**` → `lb://payment-service`

## 8. JWT Authentication

`UserService` issues signed JWT tokens on `/auth/login` and `/auth/register`. Downstream services (`RestaurantService`, `OrderService`, `PaymentService`) validate the shared `JWT_SECRET` via stateless `JwtFilter` chains and reject missing, invalid, or expired bearer tokens with HTTP `401`. `OrderService` forwards the caller's `Authorization` bearer token on OpenFeign calls to `RestaurantService` and `PaymentService`.

## 9. Role-Based Authorization

Feasto enforces three roles (`CUSTOMER`, `REGIONAL_MANAGER`, `SUPER_ADMIN`):
- **Customers** can register, manage their own profile, browse restaurants/menus, place and track their own orders, and initiate/verify payments for their own orders.
- **Regional Managers** can manage restaurants/menus, view restaurant orders, and update order statuses.
- **Super Admins** have full administrative access across users, restaurants, orders, payments, and refunds.

## 10. Supabase PostgreSQL Integration

Each business microservice persists to its own PostgreSQL schema/database via Spring Data JPA. In production, services connect to Supabase PostgreSQL using `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` supplied via environment variables (no credentials are baked into images).

## 11. Restaurant Management

`RestaurantService` (`8082`) is the authoritative owner of restaurant profiles and menu items:
- Create, list, filter by location, update, and delete restaurants (`/restaurant/**`).
- Create, list, search (`/menu-item/search`), update, toggle availability (`PATCH /menu-item/{menuItemId}/availability`), and validate menu items (`/menu-item/{menuItemId}/validate`).

## 12. Order Lifecycle

During `POST /orders`, `OrderService` (`8083`) never trusts client-supplied prices:
1. Validates every menu item and its ownership/availability against `RestaurantService` via OpenFeign (`/menu-item/{menuItemId}/validate`).
2. Computes the authoritative total from current menu prices and persists `Order` and `OrderItem` price snapshots.
3. Initiates payment with `PaymentService` via OpenFeign (`/payment/create`).
4. Records status transitions in `OrderStatusHistory` (`GET /orders/{orderId}/tracking`, `PATCH /orders/{orderId}/status`, `PATCH /orders/{orderId}/cancel`).

## 13. Razorpay Payment Integration

`PaymentService` (`8084`) integrates with the Razorpay Java SDK (`RazorpayGatewayImpl`):
- `POST /payment/initiate` and `POST /payment/create` create a Razorpay Order and persist a `Payment` record (`razorpayOrderId`, `amount`, `currency`, `status`).
- `POST /payment/verify` verifies the HMAC-SHA256 `razorpay_signature` (`razorpay_order_id|razorpay_payment_id`) against `RAZORPAY_KEY_SECRET`, marks the payment `SUCCESS`, and notifies `OrderService` via `OrderClient` using `X-Internal-Service-Secret`.
- `POST /payment/fail` records failed payment attempts and syncs failure state to `OrderService`.

## 14. Payment Webhooks

`POST /payment/webhook` accepts Razorpay webhook callbacks (`X-Razorpay-Signature`), verifies the webhook HMAC-SHA256 signature against `RAZORPAY_WEBHOOK_SECRET`, deduplicates events in `PaymentWebhookEvent` for idempotency, updates `Payment` status, and synchronizes `OrderService`.

## 15. Refund Functionality

`POST /payment/{paymentId}/refund` issues full or partial refunds through Razorpay, persists an audit record in `RefundRecord` (`RefundStatus`), updates `Payment` state, and exposes refund history via `GET /payment/{paymentId}/refunds` and `GET /payment/order/{orderId}/refunds`.

## 16. Docker Deployment

Production Dockerfiles for all six services live under `deployment/backend/` and are orchestrated by [deployment/docker-compose.yml](deployment/docker-compose.yml).

```bash
cp deployment/.env.production.example deployment/.env.production
# Populate database, JWT, internal secret, and Razorpay credentials in deployment/.env.production
docker compose --env-file deployment/.env.production -f deployment/docker-compose.yml up -d --build
```

See [deployment/README.md](deployment/README.md) for architecture support (`linux/amd64` and `linux/arm64`), health checks, and verification commands.

## 17. Local Execution Instructions

With **Java 21** and PostgreSQL configured for each service:

```bash
# 1. Start Eureka Server first
cd backend/EurekaService && ./mvnw spring-boot:run

# 2. Start business services and API Gateway (in separate terminals)
cd backend/UserService && ./mvnw spring-boot:run
cd backend/RestaurantService && ./mvnw spring-boot:run
cd backend/OrderService && ./mvnw spring-boot:run
cd backend/PaymentService && ./mvnw spring-boot:run
cd backend/APIGateway && ./mvnw spring-boot:run
```

## 18. Testing Instructions

Run Maven tests independently for each microservice:

```bash
for svc in EurekaService APIGateway UserService RestaurantService OrderService PaymentService; do
  echo "=== Testing $svc ==="
  (cd "backend/$svc" && ./mvnw test)
done
```

---

## Project Structure

```text
Feasto/
├── backend/
│   ├── APIGateway/
│   ├── EurekaService/
│   ├── UserService/
│   ├── RestaurantService/
│   ├── OrderService/
│   └── PaymentService/
├── deployment/
│   ├── backend/
│   │   ├── api-gateway/Dockerfile
│   │   ├── eureka/Dockerfile
│   │   ├── order-service/Dockerfile
│   │   ├── payment-service/Dockerfile
│   │   ├── restaurant-service/Dockerfile
│   │   └── user-service/Dockerfile
│   ├── .env.production.example
│   ├── README.md
│   └── docker-compose.yml
├── documentation/
│   ├── architecture/SYSTEM_ARCHITECTURE.md
│   ├── API_DOCUMENTATION.md
│   ├── DATABASE_SCHEMA.md
│   └── SECURITY.md
├── .dockerignore
├── .gitignore
└── README.md
```

## Team

- `2400030388` — Akshith Pola
- `2400030016` — Jayana Anjani Pavan Vardhan Naidu
- `2400031969` — Y. Pavan Kalyan

## Mentor

J. Surya Kiran Sir
