# Teamboard API

Multi-tenant task board REST API built with Java 21, Spring Boot 3, PostgreSQL (Neon), and Flyway.

## Prerequisites

- JDK 21 (`java -version`)
- Two separate PostgreSQL databases (e.g. Neon `production` and `teamboard_test` branches)

## Setup

1. Copy `.env.example` to `.env` and fill in your Neon direct (non-pooled) JDBC URLs and credentials.
2. Run the application:
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
3. Health check: `GET http://localhost:8080/actuator/health`

## Running Tests

Tests run against `TEST_DATASOURCE_*` (never `SPRING_DATASOURCE_*`):

```powershell
.\mvnw.cmd verify
```
