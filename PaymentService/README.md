# Payment Service

## Purpose

The Payment Service in Feasto is responsible for recording, persisting, and managing payment transactions for orders placed within the microservices food ordering platform. It runs as an independent microservice on port `8084` and registers with Eureka Discovery Server as `payment-service`.

## Responsibilities

- Creating payments upon request from Order Service.
- Storing payment information securely in the database.
- Managing and persisting payment amount (calculated by Order Service).
- Recording the selected payment method (e.g., UPI, CARD, COD).
- Managing payment status (e.g., `SUCCESS`).
- Retrieving payment records by payment ID (`paymentId`).
- Retrieving payment records associated with a specific order ID (`orderId`).

## Payment Request

The `PaymentRequest` is an internal service-to-service DTO received directly from Order Service (never directly from the customer).

```json
{
  "orderId": 3,
  "amount": 250.00,
  "paymentMethod": "UPI"
}
```

### Request Structure (`com.klef.sdp.payment.dto.PaymentRequest`):
- `orderId` (`Long`): The identifier of the created order.
- `amount` (`BigDecimal`): The total order amount calculated by Order Service from authoritative restaurant menu prices.
- `paymentMethod` (`String`): The payment method selected by the customer.

## Payment Response

The `PaymentResponse` returns the persisted payment details back to the caller.

```json
{
  "paymentId": 1,
  "orderId": 3,
  "amount": 250.00,
  "paymentMethod": "UPI",
  "status": "SUCCESS",
  "createdAt": "2026-09-24T01:00:00",
  "updatedAt": "2026-09-24T01:00:00"
}
```

### Response Structure (`com.klef.sdp.payment.dto.PaymentResponse`):
- `paymentId` (`Long`): Unique auto-generated identifier of the payment.
- `orderId` (`Long`): Identifier of the associated order.
- `amount` (`BigDecimal`): Final transaction amount.
- `paymentMethod` (`String`): Payment method used.
- `status` (`String`): Payment processing status (`SUCCESS`).
- `createdAt` (`LocalDateTime`): Timestamp of creation.
- `updatedAt` (`LocalDateTime`): Timestamp of last update.

## Order → Payment Communication

```
Customer
   ↓
Order Service
   ↓
Calculate order total
   ↓
Create PaymentRequest
   ↓
OpenFeign
   ↓
Payment Service
   ↓
POST /payment/create
   ↓
Save Payment
   ↓
Return PaymentResponse
   ↓
Order Service
```

## Important Business Rule

"The customer selects the payment method, but the payment amount is calculated by Order Service from the authoritative restaurant/menu prices."

The customer never supplies the payment amount directly to Payment Service.

## Payment Storage

Payments are stored in PostgreSQL table `payments` using the `Payment` JPA entity (`com.klef.sdp.payment.entity.Payment`):
- `paymentId` (`BIGINT`, Primary Key, Auto-incremented)
- `orderId` (`BIGINT`, not null)
- `amount` (`NUMERIC(38,2)`, not null)
- `paymentMethod` (`VARCHAR(255)`, not null)
- `status` (`VARCHAR(255)`, not null)
- `createdAt` (`TIMESTAMP`, not null)
- `updatedAt` (`TIMESTAMP`, not null)

## APIs

| Method | Endpoint | Request Body | Response Body | Description |
|---|---|---|---|---|
| `POST` | `/payment/create` | `PaymentRequest` | `PaymentResponse` (HTTP 201) | Creates and persists a new payment record |
| `GET` | `/payment/{paymentId}` | None | `PaymentResponse` (HTTP 200) | Retrieves payment details by payment ID |
| `GET` | `/payment/order/{orderId}` | None | `List<PaymentResponse>` (HTTP 200) | Retrieves all payment records for an order ID |

## Security

Protected endpoints require the User Service JWT:

```text
Authorization: Bearer <JWT_TOKEN>
```

Payment creation is allowed for `CUSTOMER`; payment lookup is restricted to `REGIONAL_MANAGER` and `SUPER_ADMIN` so customers cannot read another customer's payment by changing an identifier.

## Technologies

- Java 21
- Spring Boot 4.1.1
- Spring Data JPA (Hibernate)
- PostgreSQL (Supabase)
- Spring Cloud Netflix Eureka Client
- Spring Cloud OpenFeign
- Spring Cloud LoadBalancer
- Springdoc OpenAPI (Swagger UI)
- Lombok

## How It Communicates With Order Service

Payment Service registers with Eureka Service Registry under the application name `payment-service`. Order Service discovers `payment-service` via Eureka and invokes `POST /payment/create` synchronously using Spring Cloud OpenFeign via `PaymentClient`.

## How To Run

1. Configure PostgreSQL datasource credentials in `src/main/resources/application.properties`.
2. Start the Eureka Discovery Server on port `8761`.
3. Start Payment Service:

```powershell
.\mvnw.cmd spring-boot:run
```

4. Swagger UI is available at:
```
http://localhost:8084/swagger-ui/index.html
```
