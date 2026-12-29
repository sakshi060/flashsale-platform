![CI](https://github.com/sakshi060/flashsale-platform/actions/workflows/ci.yml/badge.svg?branch=feat/stage1-foundation)
# Flash Sale Platform

A high-concurrency flash sale backend built with Spring Boot 4 and PostgreSQL.
The core problem: sell limited stock to thousands of concurrent buyers **without ever overselling**.

## Tech stack

Java 21 · Spring Boot 4.1 · PostgreSQL 17 · Docker Compose · Maven

## Run locally

Prerequisites: Java 21, Docker.

```bash
docker compose up -d          # start Postgres
./mvnw spring-boot:run        # start the app (Windows: .\mvnw spring-boot:run)
```

Health check: http://localhost:8080/actuator/health

## Roadmap

| Stage | Status |
|---|---|
| Project setup, Postgres, profiles, actuator | ✅ Done |
| Product catalog REST API + Swagger | 🚧 In progress |
| JPA entities, validation, error handling, tests | ⏳ Planned |
| Order flow + zero-oversell inventory | ⏳ Planned |
| Idempotent orders, JWT auth (RS256) | ⏳ Planned |
| Redis caching, rate limiting | ⏳ Planned |
| Microservices: gateway, Kafka, outbox, saga, resilience | ⏳ Planned |
| Observability, chaos tests, Spring AI | ⏳ Planned |