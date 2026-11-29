# Feasto Backend Production Docker Deployment

This directory contains the production Dockerfiles and Docker Compose orchestration for the six Feasto backend microservices.

## Services & Ports

| Compose Service | Container Name | Port Exposure |
| --- | --- | --- |
| `eureka-service` | `feasto-eureka` | `8761:8761` (published) |
| `api-gateway` | `feasto-api-gateway` | `8080:8080` (published) |
| `user-service` | `feasto-user-service` | `8081` (internal network only) |
| `restaurant-service` | `feasto-restaurant-service` | `8082` (internal network only) |
| `order-service` | `feasto-order-service` | `8083` (internal network only) |
| `payment-service` | `feasto-payment-service` | `8084` (internal network only) |

## Supported Architectures

All six backend Dockerfiles use official multi-architecture base images (`maven:3.9.9-eclipse-temurin-21` with `--platform=$BUILDPLATFORM` for Stage 1 compilation, and `eclipse-temurin:21-jdk` for Stage 2 runtime) and support both:

- `linux/amd64` (x86_64 Intel/AMD servers)
- `linux/arm64` (aarch64 / AWS Graviton & Apple Silicon)

## Quick Start with Docker Compose

1. Create `.env.production` from the example template (never commit real secrets):

   ```bash
   cp deployment/.env.production.example deployment/.env.production
   ```

2. Populate Supabase PostgreSQL, `JWT_SECRET`, `INTERNAL_SERVICE_SECRET`, and Razorpay credentials in `deployment/.env.production`.

3. Validate Compose configuration:

   ```bash
   docker compose --env-file deployment/.env.production -f deployment/docker-compose.yml config -q
   ```

4. Build and start all six backend services:

   ```bash
   docker compose --env-file deployment/.env.production -f deployment/docker-compose.yml up -d --build
   ```

## Multi-Platform Image Builds (Buildx)

To build a multi-platform image for any backend service from the repository root:

```bash
docker buildx build \
  --platform linux/amd64,linux/arm64 \
  -f deployment/backend/api-gateway/Dockerfile \
  -t feasto-api-gateway:latest \
  .
```

## Runtime Verification

```bash
docker compose -f deployment/docker-compose.yml ps
curl -sf http://localhost:8761/
curl -sf http://localhost:8080/actuator/health
```
