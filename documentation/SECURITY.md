# Feasto Security Architecture

## Stateless JWT Authentication
- `UserService` authenticates credentials using BCrypt and signs JWT tokens with `JWT_SECRET`.
- `RestaurantService`, `OrderService`, and `PaymentService` validate incoming `Authorization: Bearer <token>` headers in stateless `JwtFilter` chains (`SecurityConfig`).
- Missing, malformed, or expired tokens are rejected with HTTP `401 Unauthorized`.

## Role-Based Access Control (RBAC)
- Roles defined in `UserService` (`Role`): `CUSTOMER`, `REGIONAL_MANAGER`, `SUPER_ADMIN`.
- Customer endpoints scope order and payment operations to the authenticated `userId` claim (`JwtUserDetails`).
- Privileged restaurant, order status, admin user creation, and refund endpoints enforce role checks.

## Internal Service-to-Service Security
- `PaymentService` and `OrderService` share `INTERNAL_SERVICE_SECRET` (`X-Internal-Service-Secret` header) to authenticate internal callbacks such as `POST /orders/{orderId}/payment-status`.
- `OrderService` propagates the caller's JWT bearer token on OpenFeign calls via `FeignConfig`.

## Razorpay Signature & Webhook Verification
- Client-confirmed payments (`POST /payment/verify`) validate HMAC-SHA256 signatures using `RAZORPAY_KEY_SECRET`.
- Webhooks (`POST /payment/webhook`) validate `X-Razorpay-Signature` using `RAZORPAY_WEBHOOK_SECRET` before mutating payment or order state.

## Secrets Hygiene
- Never commit `.env`, `.env.production`, or real credentials. Use `deployment/.env.production.example` as a template.

