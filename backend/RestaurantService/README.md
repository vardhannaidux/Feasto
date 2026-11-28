# Restaurant Service

## Purpose

Restaurant Service owns restaurants and their menu items. It provides restaurant and food search, menu CRUD, and item availability management on port `8082`, registered in Eureka as `restaurant-service`.

## Authoritative menu data

Restaurant Service is the source of truth for a menu item's restaurant ownership, current price, and availability. Order Service calls `GET /menu-item/{menuItemId}/validate` through OpenFeign before creating an order. That response supplies the restaurant ID, name, current price, and availability; no client price is trusted.

## APIs

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/restaurant/create` | Create a restaurant |
| GET | `/restaurant/all` | List restaurants |
| GET | `/restaurant/search?name=` | Search restaurants by name |
| GET | `/restaurant/location?location=` | Search restaurants by location |
| GET, PUT, DELETE | `/restaurant/{restaurantId}` | Read, update, or remove a restaurant |
| POST | `/restaurant/{restaurantId}/menu` | Create a menu item |
| GET | `/restaurant/{restaurantId}/menu` | List a restaurant menu |
| GET | `/menu-item/search?name=` | Search food items |
| GET, PUT, DELETE | `/menu-item/{menuItemId}` | Read, update, or remove a menu item |
| PATCH | `/menu-item/{menuItemId}/availability` | Change availability |
| GET | `/menu-item/{menuItemId}/validate` | Internal menu validation for Order Service |

## Data ownership

The service persists restaurants and menu items in its own PostgreSQL database. Menu items have a restaurant relationship and are validated here rather than from Order Service's database.

## Security

Protected endpoints require the User Service JWT:

```text
Authorization: Bearer <JWT_TOKEN>
```

Restaurant and menu administration requires `SUPER_ADMIN` or `REGIONAL_MANAGER`. Read and menu-validation endpoints require a valid token.

## Run

Configure its PostgreSQL properties, start Eureka Server, then run with Java 21:

```powershell
.\mvnw.cmd spring-boot:run
```

Swagger UI is provided by the Springdoc dependency.
