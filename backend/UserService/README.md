# User Service

## Purpose

User Service owns Feasto identities, registration, login, and profile management. It keeps user data in its own PostgreSQL database and registers as `user-service` with Eureka on port `8081`.

## Authentication and authorization

Public registration and login are provided under `/auth`. Passwords are hashed with BCrypt. Successful login returns a JWT bearer token; protected user APIs use stateless JWT authentication and method-level role checks.

Implemented roles are `CUSTOMER`, `REGIONAL_MANAGER`, and `SUPER_ADMIN`. Customers can access their own profile, regional managers are restricted to their own region, and super administrators have global administrative access.

## APIs

| Method | Path | Notes |
| --- | --- | --- |
| POST | `/auth/register` | Register a customer |
| POST | `/auth/login` | Authenticate and receive a JWT |
| GET | `/users/me` | Current user profile |
| GET | `/users` | List users; optional `region`, admin/manager scoped |
| GET | `/users/{id}` | Get a user subject to role/region rules |
| GET | `/users/email/{email}` | Look up a user |
| GET | `/users/region/{region}` | List a region's users |
| PUT | `/users/{id}` | Update a profile subject to authorization |
| DELETE | `/users/{id}` | Delete a user; super admin only |
| POST | `/users/admin/create` | Create an administrative user; super admin only |

The code also retains hidden legacy `/user/**` compatibility endpoints.

## Implementation decisions

Registration always assigns `CUSTOMER`; administrative roles are created only through the protected admin endpoint. The service prevents duplicate email addresses and phone numbers. It owns user data and does not access other service databases.

## Run

Set the database properties in `src/main/resources/application.properties`, start Eureka Server, then run with Java 21:

```powershell
.\mvnw.cmd spring-boot:run
```

Swagger/OpenAPI endpoints are permitted by the security configuration at `/swagger-ui/**` and `/v3/api-docs/**`.
