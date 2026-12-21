# E-Learning API

Backend REST & WebSocket API for an Udemy-style e-learning platform built as a **strictly acyclic 13-module Modular Monolith** with **Spring Boot 4.2.1**, **Java 25 (Virtual Threads)**, and **Spring Modulith 2.2.0**.

![Java 25](https://img.shields.io/badge/Java-25%20LTS-orange?logo=openjdk&logoColor=white)
![Spring Boot 4.2.1](https://img.shields.io/badge/Spring%20Boot-4.2.1-6DB33F?logo=springboot&logoColor=white)
![Spring Modulith 2.2.0](https://img.shields.io/badge/Spring%20Modulith-2.2.0-6DB33F?logo=spring&logoColor=white)
![PostgreSQL 15](https://img.shields.io/badge/PostgreSQL-15-4169E1?logo=postgresql&logoColor=white)
![OpenAPI 3](https://img.shields.io/badge/OpenAPI-3.2.0-85EA2D?logo=openapiinitiative&logoColor=black)

[Documentation Hub](./docs/README.md) · [Architecture](./docs/architecture.md) · [ERD & Schema](./docs/erd.md) · [Main Flows](./docs/main-flows.md) · [API Reference](./docs/api-reference.md)

---

## Key Engineering Highlights

- **13-Module Acyclic Modular Monolith** — Enforced by `spring-modulith-starter-core` and verified automatically by `ModulithStructureTest` (zero dependency cycles, zero `internal/` package leakage).
- **Transactional Outbox Event Flows** — `spring-modulith-starter-jpa` reliably delivers `PaymentCompletedEvent` → `OrderCompletedEvent` across `payment`, `order`, and `learning` via the `event_publication` table.
- **Java 25 Virtual Threads** — Enabled globally (`spring.threads.virtual.enabled: true`) so blocking JDBC, SMTP, Cloudinary, and Google OAuth2 (`RestClient`) calls run without platform-thread bottlenecks.
- **Unified API Contract & Global `snake_case`** — Standardized `ApiResponse<T>`, `PageResponse<T>`, and `GlobalExceptionHandler` with Jackson 3 `SNAKE_CASE` naming across 33 REST controllers (144 endpoints), plus 3 binary `byte[]` endpoints.
- **Rich Platform Integrations** — Stateless JWT (`jjwt 0.12.6`) + Google OAuth2, VNPay v2.1.0 checkout, Cloudinary media storage, SMTP OTP/password-reset emails, real-time STOMP/SockJS lecture Q&A, and Apache POI `.xlsx` analytics exports.

---

## Architecture Snapshot

Solid arrows show direct downward dependencies through public `@NamedInterface` contracts (`service/`, `api/`, `model/`). Dashed arrows show asynchronous domain events published through Spring Modulith's transactional outbox.

```mermaid
flowchart TD
    common["common (OPEN)"]

    notification["notification (L1): SMTP Mail"]
    media["media (L1): Cloudinary"]
    payment["payment (L1): VNPay"]

    identity["identity (L2): Auth, User, Student"]
    course["course (L3): Catalog & Curriculum"]
    order["order (L4): Cart, Coupon, Promotion, Order"]

    review["review (L5): Reviews"]
    classroom["classroom (L5): Virtual Classroom"]

    learning["learning (L6): Progress & Notes"]
    discussion["discussion (L7): Q&A & WebSocket"]

    analytics["analytics (L8): Dashboard & Exports"]
    composition["composition (L8): Cross-Module Reads"]

    identity --> notification
    course --> identity
    course --> media
    order --> identity
    order --> course
    order --> payment

    review --> identity
    review --> course
    review --> order
    classroom --> identity
    classroom --> course
    classroom --> media

    learning --> identity
    learning --> course
    learning --> order
    learning --> review

    discussion --> identity
    discussion --> course
    discussion --> order
    discussion --> learning

    analytics --> identity
    analytics --> course
    analytics --> order
    analytics --> payment
    analytics --> review
    analytics --> learning

    composition --> identity
    composition --> course
    composition --> order
    composition --> review
    composition --> classroom
    composition --> learning

    payment -. "PaymentCompletedEvent" .-> order
    order -. "OrderCompletedEvent" .-> learning

    notification -.-> common
    media -.-> common
    payment -.-> common
    identity -.-> common
    course -.-> common
    order -.-> common
    review -.-> common
    classroom -.-> common
    learning -.-> common
    discussion -.-> common
    analytics -.-> common
    composition -.-> common
```

Explore the full documentation suite:

- [Documentation Index](./docs/README.md) — Tech stack, module overview, API conventions, and RBAC matrix.
- [Architecture](./docs/architecture.md) — Layer/boundary matrix, package layout, outbox pattern, and verification rules.
- [ERD & Database Schema](./docs/erd.md) — Mermaid ER diagrams for all 33 JPA entities, join tables, outbox table, and enums.
- [Main Business Flows](./docs/main-flows.md) — Sequence & workflow diagrams for auth, publishing, VNPay checkout, learning, classroom, Q&A, and exports.
- [API Reference](./docs/api-reference.md) — Complete catalog of all 35 controllers (144 REST endpoints, 3 binary endpoints, STOMP WebSocket destinations).

---

## Quick Start

### Prerequisites

- **JDK 25 LTS** (e.g., Eclipse Temurin 25)
- **Docker** (with Docker Compose) for local PostgreSQL 15
- **Maven Wrapper** (`./mvnw` / `.\mvnw.cmd`) — bundled in the repo

### 1. Configure environment variables

Copy [`.env.example`](./.env.example) to `.env` and set a secret key of at least 32 characters for `JWT_SECRET`:

```bash
# Linux / macOS
cp .env.example .env
```

```powershell
# Windows PowerShell
Copy-Item .env.example .env
```

### 2. Start PostgreSQL 15

[`compose.yml`](./compose.yml) starts container `elearning-db` (`postgres:15`) on port `5432` with user `root`, password `password`, and database `elearning`:

```bash
docker compose up -d
```

*(Optional)* Load sample seed data from [`elearning_data.sql`](./elearning_data.sql) after the schema is created:

```bash
docker exec -i elearning-db psql -U root -d elearning < elearning_data.sql
```

### 3. Run the application

```bash
# Linux / macOS
./mvnw spring-boot:run
```

```powershell
# Windows PowerShell
.\mvnw.cmd spring-boot:run
```

### Local Endpoints

| Service | URL |
|---|---|
| REST API Base | `http://localhost:8080/api/v1` |
| Swagger UI | `http://localhost:8080/swagger-ui.html` |
| OpenAPI Spec | `http://localhost:8080/v3/api-docs` |
| Health Check | `http://localhost:8080/actuator/health` |
| WebSocket (STOMP / SockJS) | `ws://localhost:8080/ws` · `http://localhost:8080/sockjs/ws` |

---

## Configuration & Environment Variables

`springboot4-dotenv` automatically loads `.env` at startup. Currently, `JWT_SECRET` is read from `.env`; all other integration keys live in [`src/main/resources/application.yml`](./src/main/resources/application.yml).

| Key / Prefix | Required | Purpose |
|---|---|---|
| `JWT_SECRET` (`.env`) | Yes | Secret signing key for HS256 JWT tokens (`jwt.secret`) |
| `spring.datasource.*` | Yes | PostgreSQL JDBC URL, username, and password |
| `spring.mail.*` | Optional | SMTP server (Gmail TLS, port `587`) for OTP & password-reset emails |
| `spring.cloudinary.*` | Optional | Cloudinary account name, API key, and secret for media uploads |
| `ui.url` / `ui.forgot-password.url` | Optional | Frontend base URL and password-reset redirect link |
| `outbound.identity.*` | Optional | Google OAuth2 `client-id`, `client-secret`, and `redirect-uri` |
| `payment.vnPay.*` | Optional | VNPay gateway URL, `tmnCode`, `secretKey`, `returnUrl`, and version |

> **Security Note:** Before deploying publicly, externalize hardcoded SMTP, Cloudinary, Google OAuth2, and VNPay credentials from `application.yml` into environment variables, rotate any previously committed secrets, and remove `.env` from Git tracking (keep only `.env.example`).

---

## API Contract Preview

All JSON REST endpoints use `snake_case` naming and return `ApiResponse<T>` with HTTP `200 OK` (except the 3 binary `byte[]` download/export endpoints):

**Success**

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 5,
    "total_elements": 92,
    "content": []
  }
}
```

**Error**

```json
{
  "status": "400",
  "message": "Course 99 not found",
  "data": "course_not_found"
}
```

See the full [API Reference](./docs/api-reference.md) for all endpoints, role-based access rules, and WebSocket destinations.

---

## Testing & Architecture Verification

Verify Spring Modulith boundaries (cycles, encapsulation, and PlantUML/AsciiDoc generation in `target/spring-modulith-docs/`):

```powershell
.\mvnw.cmd test "-Dtest=ModulithStructureTest"
```

Run service and controller test suites:

```powershell
.\mvnw.cmd test "-Dtest=*ServiceTest,*ControllerTest"
```

*(On Linux/macOS, replace `.\mvnw.cmd` with `./mvnw`.)*

---

## Design Diagrams

<details>
<summary>Expand legacy UML diagrams (use case, sequence, and class diagrams)</summary>

### Use Case Diagram
![Use Case Diagram](./screenshots/usecase-diagram.png)

### Sequence Diagram
![Sequence Diagram](./screenshots/sequence-diagram.drawio.png)

### Class Diagram
![Class Diagram](./screenshots/class-diagram.drawio.svg)

</details>

---

## Roadmap

- [ ] **Testcontainers PostgreSQL integration suite** — Replace deferred test DB setup with ephemeral PostgreSQL containers for repository and full-stack tests.
- [ ] **Redis caching & token store** — Enable the commented Redis starter in `pom.xml` for catalog caching, rate limiting, and JWT revocation.
- [ ] **`CourseCompositionService` live enrichment** — Aggregate live discounted price, average rating, and learner completion flags in `composition` so `course` (L3) stays strictly decoupled from `order`, `review`, and `learning`.
- [ ] **CI workflow status badge** — Wire automated build, test, and `ModulithStructureTest` checks into `.github/workflows/cicd.yml` and surface a live status badge.
