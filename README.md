# E-Learning API

Backend REST & WebSocket API for an Udemy-style e-learning platform built as a **strictly acyclic 11-module Modular Monolith** with **Spring Boot 4.2.1**, **Java 25 (Virtual Threads)**, and **Spring Modulith 2.2.0**.

![Java 25](https://img.shields.io/badge/Java-25%20LTS-orange?logo=openjdk&logoColor=white)
![Spring Boot 4.2.1](https://img.shields.io/badge/Spring%20Boot-4.2.1-6DB33F?logo=springboot&logoColor=white)
![Spring Modulith 2.2.0](https://img.shields.io/badge/Spring%20Modulith-2.2.0-6DB33F?logo=spring&logoColor=white)
![PostgreSQL 15](https://img.shields.io/badge/PostgreSQL-15-4169E1?logo=postgresql&logoColor=white)
![OpenAPI 3](https://img.shields.io/badge/OpenAPI-3.2.0-85EA2D?logo=openapiinitiative&logoColor=black)

[Documentation Hub](./docs/README.md) · [Architecture](./docs/system-design/architecture.md) · [ERD & Schema](./docs/system-design/erd.md) · [Main Flows](./docs/main-flows.md) · [API Reference](./docs/system-design/api-reference.md)

---

## Key Engineering Highlights

- **11-Module Acyclic Modular Monolith** — Enforced by `spring-modulith-starter-core` and verified automatically by `ModulithStructureTest` (zero dependency cycles, zero `internal/` package leakage).
- **Transactional Outbox Event Flows** — `spring-modulith-starter-jpa` reliably delivers `PaymentCompletedEvent` → `OrderCompletedEvent` across `payment`, `order`, and `learning` via the `event_publication` table.
- **Java 25 Virtual Threads** — Enabled globally (`spring.threads.virtual.enabled: true`) so blocking JDBC, SMTP, S3, and Google OAuth2 (`RestClient`) calls run without platform-thread bottlenecks.
- **Unified API Contract & Global `snake_case`** — Standardized `ApiResponse<T>`, `PageResponse<T>`, and `GlobalExceptionHandler` with Jackson 3 `SNAKE_CASE` naming across 25 REST controllers (111 endpoints), plus 3 binary `byte[]` endpoints.
- **Rich Platform Integrations** — Stateless JWT (`jjwt 0.12.6`) + Google OAuth2, VNPay v2.1.0 checkout, bank transfers through SePay, images and private lecture videos on S3 and CloudFront, SMTP OTP/password-reset emails, real-time STOMP/SockJS lecture Q&A, and Apache POI `.xlsx` analytics exports.

---

## Architecture Snapshot

Solid arrows show direct downward dependencies through public `@NamedInterface` contracts (`service/`, `api/`, `model/`). Dashed arrows show asynchronous domain events published through Spring Modulith's transactional outbox.

```mermaid
flowchart TD
    common["common (OPEN)"]

    notification["notification (L8): Bell, Realtime & Email"]
    media["media (L2): S3 & CloudFront"]
    payment["payment (L3): VNPay & SePay"]

    identity["identity (L1): Auth, User, Student"]
    course["course (L3): Catalog & Curriculum"]
    order["order (L4): Cart, Coupon, Promotion, Order"]

    review["review (L5): Reviews"]

    learning["learning (L6): Progress & Notes"]
    discussion["discussion (L7): Q&A & WebSocket"]

    analytics["analytics (L8): Dashboard & Exports"]

    course --> identity
    course --> media
    order --> identity
    order --> course
    order --> payment

    payment --> identity

    review --> identity
    review --> course
    review --> order
    review --> media

    learning --> identity
    learning --> course
    learning --> order
    learning --> review
    learning --> media

    discussion --> identity
    discussion --> course
    discussion --> order
    discussion --> learning
    discussion --> media

    analytics --> identity
    analytics --> course
    analytics --> order
    analytics --> review
    analytics --> learning

    notification --> identity
    notification --> course
    notification --> order
    notification --> payment
    notification --> discussion

    payment -. "PaymentCompletedEvent" .-> order
    order -. "OrderCompletedEvent" .-> learning
    order -. "OrderCompletedEvent" .-> notification

    notification -.-> common
    media -.-> common
    payment -.-> common
    identity -.-> common
    course -.-> common
    order -.-> common
    review -.-> common
    learning -.-> common
    discussion -.-> common
    analytics -.-> common
```

Explore the full documentation suite:

- [Documentation Index](./docs/README.md) — Tech stack, module overview, API conventions, and RBAC matrix.
- [Architecture](./docs/system-design/architecture.md) — Layer/boundary matrix, package layout, outbox pattern, and verification rules.
- [ERD & Database Schema](./docs/system-design/erd.md) — Mermaid ER diagrams for all 25 JPA entities, join tables, outbox table, and enums.
- [Main Business Flows](./docs/main-flows.md) — Sequence & workflow diagrams for auth, publishing, checkout, learning, Q&A, and exports.
- [API Reference](./docs/system-design/api-reference.md) — Complete catalog of all 27 controllers (115 REST endpoints, 3 binary endpoints, STOMP WebSocket destinations).

---

## Quick Start

### Prerequisites

- **JDK 25 LTS** (e.g., Eclipse Temurin 25)
- **Docker** (with Docker Compose) for local PostgreSQL 15
- **Maven Wrapper** (`./mvnw` / `.\mvnw.cmd`) — bundled in the repo

### 1. Configure environment variables

Copy [`.env.example`](./.env.example) to `.env` then fill in your credentials. `JWT_SECRET` must be at least 32 characters. Every variable must be present or the app will not start; keep the placeholder values for integrations you do not use:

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

`springboot4-dotenv` automatically loads `.env` at startup. Credentials come from environment variables. The other settings are in `src/main/resources`:

| File | Content |
|---|---|
| [`application.yml`](./src/main/resources/application.yml) | What is the same everywhere |
| [`application-dev.yml`](./src/main/resources/application-dev.yml) | Your own machine: local database and website, VNPay sandbox, port `8080`. Used when no profile is set |
| [`application-prod.yml`](./src/main/resources/application-prod.yml) | The server: addresses from environment variables, port `8082`. Set `SPRING_PROFILES_ACTIVE=prod` |

Tests use [`application-test.yml`](./src/test/resources/application-test.yml).

| Variable | Purpose |
|---|---|
| `JWT_SECRET` | Secret signing key for HS256 JWT tokens |
| `MFA_ENCRYPTION_KEY` | 32 random bytes in Base64, used to encrypt authenticator app secrets. Back it up: if it is lost, nobody with MFA can log in |
| `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | PostgreSQL login |
| `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | SMTP login (Gmail TLS, port `587`) for account emails and notifications |
| `MEDIA_S3_REGION`, `MEDIA_S3_BUCKET`, `MEDIA_PUBLIC_BASE_URL` | S3 bucket for images, files and videos, and the address of its CloudFront distribution |
| `MEDIA_CLOUDFRONT_KEY_PAIR_ID`, `MEDIA_CLOUDFRONT_PRIVATE_KEY` | Sign the links for watching videos. The private key (RSA, PKCS#8) is Base64 on one line |
| `MEDIA_VIDEO_LINK_TTL` | Optional. How long a watch link works, default `4h` |
| `OUTBOUND_IDENTITY_CLIENT_ID`, `OUTBOUND_IDENTITY_CLIENT_SECRET` | Google OAuth2 client |
| `PAYMENT_VNPAY_TMN_CODE`, `PAYMENT_VNPAY_SECRET_KEY` | VNPay merchant code and signing key |
| `PAYMENT_SEPAY_API_KEY`, `PAYMENT_SEPAY_BANK`, `PAYMENT_SEPAY_ACCOUNT_NUMBER`, `PAYMENT_SEPAY_ACCOUNT_NAME` | Key that SePay sends with its webhook, and the bank account for transfers |
| `UI_URL` | Address of the website, used in emails and to return from Google, GitHub and VNPay. **Required with `prod`**. Default with `dev`: `http://localhost:3000` |
| `UI_INSTRUCTOR_URL`, `UI_ADMIN_URL` | Addresses of the instructor and admin sites. Each site signs in only its own accounts, so these and `UI_URL` must be different and have no path. **Required with `prod`**. Defaults with `dev`: `http://instructor.localhost:3000`, `http://admin.localhost:3000` |
| `SPRING_DATASOURCE_URL` | **Required with `prod`**. Address of the database, for example `jdbc:postgresql://elearning-db:5432/elearning` |
| `PAYMENT_VNPAY_URL`, `PAYMENT_VNPAY_QUERY_URL` | **Required with `prod`**. VNPay's payment page and its API for asking about payments. Both must be from the same environment, sandbox or production |
| `UI_LINK_MY_COURSES`, `UI_LINK_STUDENT_QUESTION`, `UI_LINK_INSTRUCTOR_QUESTION`, `UI_LINK_INSTRUCTOR_COURSE`, `UI_LINK_ADMIN_PAYMENTS` | Optional. Where the button of each notification email leads, see below. Default: `UI_URL` |
| `LOG_FILE` | Optional. Also writes logs to this file, for example `logs/elearning.log` |

The links in emails can contain placeholders, for example `UI_LINK_STUDENT_QUESTION=https://example.com/learn/{course_slug}?question={question_id}`:

| Variable | Email | Placeholders |
|---|---|---|
| `UI_LINK_MY_COURSES` | Purchase completed | None |
| `UI_LINK_STUDENT_QUESTION` | New answer, to a student | `{course_slug}`, `{lecture_id}`, `{question_id}` |
| `UI_LINK_INSTRUCTOR_QUESTION` | New question or answer, to the course owner | `{course_id}`, `{lecture_id}`, `{question_id}` |
| `UI_LINK_INSTRUCTOR_COURSE` | Course reviewed | `{course_id}` |
| `UI_LINK_ADMIN_PAYMENTS` | Payment needs an admin | `{kind}` |

### Media storage on AWS

[`infra/aws/media-storage.yml`](./infra/aws/media-storage.yml) creates the bucket and the CloudFront distribution. Images and files are public, videos need a signed link. Create the keys and the stack in Bash:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem
openssl pkey -in private.pem -pubout -out public.pem
aws cloudformation deploy --stack-name elearning-media --template-file infra/aws/media-storage.yml \
  --capabilities CAPABILITY_IAM \
  --parameter-overrides UiOrigin=http://localhost:3000 VideoPublicKey="$(cat public.pem)"
```

- The outputs of the stack are the values for the variables above. Attach the policy in `ApiPolicyArn` to the user or role that runs the API, which finds its AWS login by itself (a local profile or an IAM role).
- Value for `MEDIA_CLOUDFRONT_PRIVATE_KEY`: `openssl pkcs8 -topk8 -nocrypt -in private.pem -outform DER | base64 -w0`. Keep `private.pem` out of the repository.
- **Without an AWS account,** put any text into these variables, and an `https://` address into `MEDIA_PUBLIC_BASE_URL`. The app starts, but uploads and videos do not work.

> **Security Note:** Never commit `.env`. Only `.env.example`, which holds placeholders, belongs in Git.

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

See the full [API Reference](./docs/system-design/api-reference.md) for all endpoints, role-based access rules, and WebSocket destinations.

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
- [ ] **`CourseCompositionService` live enrichment** — Aggregate live discounted price, average rating, and learner completion flags in a module above them so `course` (L3) stays strictly decoupled from `order`, `review`, and `learning`.
- [ ] **CI workflow status badge** — Wire automated build, test, and `ModulithStructureTest` checks into `.github/workflows/cicd.yml` and surface a live status badge.
