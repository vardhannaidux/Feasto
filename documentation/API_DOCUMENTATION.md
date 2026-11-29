# Feasto Backend API Documentation

All external API traffic enters through `APIGateway` (`http://localhost:8080`). Individual services also expose Springdoc OpenAPI UI at `/swagger-ui/index.html` and schema at `/v3/api-docs`.

## User & Auth APIs (`UserService` — `8081`)

- `POST /auth/register` — Register a new user
- `POST /auth/login` — Authenticate and receive JWT token
- `GET /users/me` — Get current authenticated user profile
- `GET /users`, `GET /users/{id}`, `GET /users/email/{email}`, `GET /users/region/{region}` — User lookups
- `PUT /users/{id}`, `DELETE /users/{id}` — Update or delete user
- `POST /users/admin/create` — Admin user creation
- Legacy `/user/*` routes: `GET /user/`, `POST /user/add`, `POST /user/register`, `POST /user/login`, `GET /user/displayall`, `GET /user/display/{id}`, `PUT /user/update/{id}`, `DELETE /user/delete/{id}`

## Restaurant & Menu APIs (`RestaurantService` — `8082`)

- `POST /restaurant`, `GET /restaurant`, `GET /restaurant/location`, `GET /restaurant/{restaurantId}`, `PUT /restaurant/{restaurantId}`, `DELETE /restaurant/{restaurantId}`
- `POST /restaurant/{restaurantId}/menu`, `GET /restaurant/{restaurantId}/menu`
- `GET /menu-item/search`, `GET /menu-item/{menuItemId}`, `GET /menu-item/{menuItemId}/validate`
- `PUT /menu-item/{menuItemId}`, `PATCH /menu-item/{menuItemId}/availability`, `DELETE /menu-item/{menuItemId}`

## Order APIs (`OrderService` — `8083`)

- `POST /orders` — Place an order (server-side price validation via `RestaurantService`)
- `GET /orders/{orderId}` — Fetch order details
- `GET /orders/user/{userId}` — List orders for a user
- `GET /orders/restaurant/{restaurantId}` — List orders for a restaurant
- `GET /orders/status/{status}` — Filter orders by status
- `GET /orders/{orderId}/tracking` — Order status history timeline
- `PATCH /orders/{orderId}/status` — Update order status
- `PATCH /orders/{orderId}/cancel` — Cancel order
- `POST /orders/{orderId}/payment-status` — Internal callback from `PaymentService`

## Payment & Refund APIs (`PaymentService` — `8084`)

- `POST /payment/create` — Internal/order-driven payment creation
- `POST /payment/initiate` — Initiate Razorpay order for an existing order
- `POST /payment/verify` — Verify Razorpay payment signature (`razorpay_order_id`, `razorpay_payment_id`, `razorpay_signature`)
- `POST /payment/fail` — Record payment failure and sync order status
- `POST /payment/webhook` — Razorpay webhook receiver (`X-Razorpay-Signature`)
- `GET /payment/all`, `GET /payment/{paymentId}`, `GET /payment/order/{orderId}`, `GET /payment/razorpay-order/{razorpayOrderId}`
- `POST /payment/{paymentId}/refund` — Issue full/partial Razorpay refund
- `GET /payment/{paymentId}/refunds`, `GET /payment/order/{orderId}/refunds` — Refund history

