# Feasto Database Schema Overview

Each business microservice owns its own PostgreSQL tables via Spring Data JPA. Services never query another service's database directly.

## UserService
- **`User`** (`Role`: `CUSTOMER`, `REGIONAL_MANAGER`, `SUPER_ADMIN`) — stores user identity, email, BCrypt password hash, role, and region metadata.

## RestaurantService
- **`Restaurant`** — stores restaurant metadata, location, and ownership attributes.
- **`MenuItem`** — stores item name, description, price, availability flag, and restaurant association.

## OrderService
- **`Order`** (`OrderStatus`) — stores customer ID, restaurant ID, server-calculated total amount, and current order status.
- **`OrderItem`** — stores menu item ID, quantity, and historical unit price snapshot at order time.
- **`OrderStatusHistory`** — stores timestamped order lifecycle transitions for tracking.

## PaymentService
Flyway migration `V2__payments_sync_and_audit.sql` + JPA entities:
- **`Payment`** (`PaymentMethod`, `PaymentStatus`) — stores `orderId`, `amount`, `currency`, `razorpayOrderId`, `razorpayPaymentId`, `razorpaySignature`, and payment lifecycle state.
- **`PaymentWebhookEvent`** — stores deduplicated Razorpay webhook event IDs, event types, and processing audit metadata.
- **`RefundRecord`** (`RefundStatus`) — stores Razorpay refund IDs, payment/order references, refund amounts, reasons, and status.

