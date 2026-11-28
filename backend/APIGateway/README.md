# API Gateway

## Purpose

API Gateway is Feasto's external HTTP entry point. It runs on port `8080`, registers with Eureka as `api-gateway`, and uses load-balanced `lb://` routes rather than hard-coded service hosts.

## Configured routes

| Route ID | Paths | Target |
| --- | --- | --- |
| `user-service` | `/users/**`, `/user/**`, `/auth/**` | `lb://user-service` |
| `restaurant-service` | `/restaurant/**`, `/menu-item/**` | `lb://restaurant-service` |
| `order-service` | `/orders/**` | `lb://order-service` |
| `payment-service` | `/payment/**`, `/payments/**` | `lb://payment-service` |

The route definitions are in `src/main/resources/application.properties`. The gateway does not own business data; it forwards requests to services discovered through Eureka.

## Run

Start Eureka Server and the target services, then run the gateway with Java 21:

```powershell
.\mvnw.cmd spring-boot:run
```
