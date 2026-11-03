# Order Service

## Purpose

Order Service creates and tracks orders on port `8083` as `order-service` in Eureka. It owns order records, order items, item-price snapshots, and status history.

## Authoritative price and validation

The client sends `userId`, `restaurantId`, `items` (`itemId`, `quantity`), and `paymentMethod`. It does not send an authoritative price.

For every requested item, Order Service calls Restaurant Service through the existing `RestaurantClient` OpenFeign client. It rejects items that belong to another restaurant or are unavailable, uses the returned current price to calculate each subtotal and total, and saves that price in `OrderItem` as an order-time snapshot. A missing menu item is returned as a not-found error from the validation call.

## Workflow

```text
Customer
  -> Order Service
  -> Restaurant Service: validate item, ownership, availability, current price
  -> calculate item subtotals and order total
  -> save order and price snapshots
  -> Payment Service: server-calculated amount
  -> payment result updates order status when payment fails
```

## Payment Integration

1. Customer creates an order by sending `userId`, `restaurantId`, `items` (with `itemId` and `quantity`), and `paymentMethod` to `POST /orders`.
2. Order Service validates each requested menu item with Restaurant Service via `RestaurantClient`.
3. Restaurant Service provides authoritative menu item existence, ownership, availability, and current prices.
4. Order Service calculates item subtotals and the overall `totalAmount` (`price × quantity`).
5. Order Service creates an internal `PaymentRequest` containing `orderId`, `amount` (`totalAmount`), and `paymentMethod`.
6. Order Service calls Payment Service synchronously through `PaymentClient` (`POST /payment/create`).
7. Payment Service creates and stores the payment record with status `SUCCESS`.
8. Payment Service returns `PaymentResponse` to Order Service.
9. Order Service handles the payment result: if the payment is successful, the order remains `PLACED`; if payment fails, the order status is updated to `PAYMENT_FAILED` and recorded in order status history.

### Sequence Diagram

```
Customer
   |
   | POST /orders
   v
Order Service
   |
   | validate item
   v
Restaurant Service
   |
   | price + availability
   v
Order Service
   |
   | POST /payment/create
   v
Payment Service
   |
   | PaymentResponse
   v
Order Service
   |
   v
Order Status
```

## APIs

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/orders` | Create an order and initiate payment |
| GET | `/orders/{orderId}` | Get an order |
| GET | `/orders/user/{userId}` | List a user's orders |
| GET | `/orders/restaurant/{restaurantId}` | List a restaurant's orders |
| GET | `/orders/status/{status}` | List orders by status |
| PATCH | `/orders/{orderId}/status?status=` | Advance a valid order status transition |
| PATCH | `/orders/{orderId}/cancel` | Cancel an eligible order |
| GET | `/orders/{orderId}/tracking` | Get ordered status history |

## Business rules

- A requested menu item must belong to the supplied restaurant.
- Unavailable items cannot create an order.
- Quantities must be at least one.
- Each total is calculated with Restaurant Service's current price; a client-supplied `price` is not part of the request DTO or Swagger schema.
- Payment Service receives the calculated `totalAmount`, never an amount from the customer.

## Security

Protected endpoints require the User Service JWT:

```text
Authorization: Bearer <JWT_TOKEN>
```

Customers can create, view, track, cancel, and list only their own orders. Regional managers and super administrators handle operational order queries and status changes. The existing Feign calls forward the incoming bearer token.

## Run and API documentation

Configure the Order Service PostgreSQL connection, start Eureka, Restaurant Service, and Payment Service, then use Java 21:

```powershell
.\mvnw.cmd spring-boot:run
```

OpenAPI is configured in `OpenApiConfig`; Swagger UI is available at `/swagger-ui/index.html` while the service is running.

## Tests

`OrderServiceTest` uses JUnit and Mockito to verify:
- Synchronous communication with Payment Service via `PaymentClient`.
- Current-price multiplication and single/multiple item total calculation.
- Payment request payload constructed with order ID, calculated amount, and payment method.
- Order status transition to `PAYMENT_FAILED` upon payment failure.
- Wrong-restaurant rejection and unavailable-item rejection.
- Absence of price fields in customer request DTOs.
