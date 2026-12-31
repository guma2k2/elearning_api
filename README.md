# E-Learning API

The backend of an online course marketplace. Instructors publish video courses, students buy and complete them, and admins run the platform.

![Java 25](https://img.shields.io/badge/Java-25-orange?logo=openjdk&logoColor=white)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![Spring Modulith 2.2](https://img.shields.io/badge/Spring%20Modulith-2.2-6DB33F?logo=spring&logoColor=white)
![PostgreSQL 15](https://img.shields.io/badge/PostgreSQL-15-4169E1?logo=postgresql&logoColor=white)
![Redis 7](https://img.shields.io/badge/Redis-7-DC382D?logo=redis&logoColor=white)

**11 modules · 170+ REST endpoints · 1,300+ test methods**

[Website repository](https://github.com/guma2k2/elearning_ui) · [Documentation](./docs/README.md) · [Business flows](./docs/main-flows.md) · [Feature specs](./docs/specs)

## What it does

| Students | Instructors | Admins |
|---|---|---|
| Search courses, and pay with VNPay or a bank transfer | Build courses with videos, lectures and quizzes | Review courses before they are published |
| Watch videos, take quizzes and write notes | Answer questions from students in real time | Manage users, categories, coupons and promotions |
| Earn certificates that anyone can verify | See revenue, earnings and payouts | Handle refunds, payouts and platform settings |

## Engineering highlights

- **Purchases survive failures.** Payment and enrollment are separate steps connected by events that are saved in the database. Failed steps are retried, and a job asks VNPay about payments whose result never arrived. [Retry](./src/main/java/com/backend/elearning/order/internal/PurchaseEventRetry.java) · [Reconciliation](./src/main/java/com/backend/elearning/payment/internal/PaymentReconciliation.java)
- **Double payments are caught.** A new order replaces older unpaid orders for the same course. Money that still arrives twice is flagged for a refund. [Spec 004](./docs/specs/004-no-double-payment.md)
- **Limits hold when requests arrive together.** Database locks protect the coupon limits and the shared storage limit, and tests send requests at the same time to check them. [Storage limit](./src/main/java/com/backend/elearning/media/internal/StorageSpace.java)
- **Logins can be protected and ended.** Accounts can use an authenticator app, repeated failures lock the login, and users can log out any of their devices. [MFA](./docs/specs/007-totp-mfa.md) · [Sessions](./docs/specs/005-login-sessions.md)
- **Course videos stay private.** The browser uploads them straight to S3. Watching needs access to the lecture and a signed CloudFront link that expires. [Spec 016](./docs/specs/016-media-statistics-reviews-and-qa.md)
- **Module boundaries are tested.** A test fails when modules depend on each other in a circle or use each other's internal code. [ModulithStructureTest](./src/test/java/com/backend/elearning/ModulithStructureTest.java)

## Architecture

One Spring Boot application, split into modules with clear boundaries. This keeps the deployment simple and the code separated.

```mermaid
flowchart LR
    User([Student, instructor, admin]) --> Web[Next.js website]
    Web --> API[Spring Boot API<br/>11 modules]
    API --> DB[(PostgreSQL)]
    API --> Redis[(Redis)]
    API --> Media[S3 and CloudFront]
    API --> Pay[VNPay and SePay]
    API --> Mail[Email]
```

Modules react to each other through events. This is what happens after a purchase:

```mermaid
flowchart LR
    Pay[Payment confirmed] -->|PaymentCompletedEvent| Order[Order completed]
    Order -->|OrderCompletedEvent| Learn[Student enrolled]
    Order -->|OrderCompletedEvent| Notify[Student notified]
```

More detail: [module diagram and rules](./docs/system-design/architecture.md) · [database schema](./docs/system-design/erd.md) · [API for frontend developers](./docs/system-design/frontend-integration.md)

## Tech stack

| Area | Technology |
|---|---|
| Language and framework | Java 25 with virtual threads, Spring Boot 4.2, Spring Modulith 2.2 |
| Data | PostgreSQL, Spring Data JPA, Redis for caching, rate limits and short-lived codes |
| Security | Spring Security, JWT with server-side sessions, TOTP, Google and GitHub login |
| Realtime | WebSocket with STOMP |
| Integrations | VNPay, SePay, Amazon S3, CloudFront, SMTP |
| Testing | JUnit, Mockito, Testcontainers |

## Run it locally

You need **JDK 25** and **Docker**. The commands are for Bash. On Windows, use Git Bash.

1. Create your settings. `JWT_SECRET` needs at least 32 characters, and `MFA_ENCRYPTION_KEY` needs the output of `openssl rand -base64 32`. Keep the placeholders for services you don't use.

   ```bash
   cp .env.example .env
   ```

2. Start PostgreSQL and Redis:

   ```bash
   docker compose up -d
   ```

3. Optional: load the sample courses, users and orders. Do this before the first start, while the database is still empty. If the command cannot connect, wait a few seconds and run it again:

   ```bash
   docker compose exec -T postgres psql -q -v ON_ERROR_STOP=1 -U root -d elearning < elearning_data.sql
   ```

4. Start the API. Without the sample data, it creates empty tables:

   ```bash
   ./mvnw spring-boot:run
   ```

5. Open the API documentation at <http://localhost:8080/swagger-ui.html>.

The sample accounts all have the password `demo-password`. They are only for your own machine:

| Role | Email |
|---|---|
| Student | `student@example.com` |
| Instructor | `instructor@example.com` |
| Admin | `admin@example.com` |

With placeholders, the API starts, but emails, uploads, payments and social logins don't work. All settings are described in [Configuration](./docs/configuration.md).

## Tests

About 190 test classes. Around 100 of them call the real endpoints or services against PostgreSQL in Docker, instead of a mocked database.

```bash
./mvnw test
```

## How features are built

Each larger feature starts as a short [spec](./docs/specs) with its rules, error cases and a checklist. The code and tests follow from it, and the checklist is ticked at the end. [Spec 020](./docs/specs/020-sign-in-by-site.md) is a good example.
