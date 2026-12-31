# E-Learning API Documentation

Comprehensive feature, architecture, database schema, business flow, and API documentation for `elearning_api` — a modular monolith backend built with **Spring Boot 4.2.1**, **Java 25 (Virtual Threads)**, and **Spring Modulith 2.2.0**.

---

## Documentation Index

| Document | Description |
|---|---|
| [Architecture](./system-design/architecture.md) | Spring Modulith 2.2 module map, dependency rules, package layout, outbox events, and verification |
| [ERD & Database Schema](./system-design/erd.md) | Mermaid Entity-Relationship Diagrams for the JPA entities, join tables, outbox table, and enums |
| [Main Business Flows](./main-flows.md) | End-to-end sequence & workflow diagrams for auth, course publishing, VNPay checkout, learning, WebSocket Q&A, analytics, and media |
| [Configuration](./configuration.md) | Environment variables, links in emails, and media storage on AWS |
| [API Reference](./system-design/api-reference.md) | REST endpoints, binary endpoints and WebSocket STOMP destinations, and `snake_case` JSON examples |

---

## Tech Stack

| Layer | Technology |
|---|---|
| Runtime & Concurrency | **Java 25 LTS** with `spring.threads.virtual.enabled: true` |
| Framework | **Spring Boot 4.2.1** (`spring-boot-starter-webmvc`, Spring Security 7.2, Spring Data JPA 4.2 / Hibernate 7.4) |
| Modular Architecture | **Spring Modulith 2.2.0** (`spring-modulith-starter-core`, `spring-modulith-starter-jpa` transactional outbox) |
| Database | **PostgreSQL** (tests use a Testcontainers PostgreSQL) |
| Authentication | JWT (`jjwt 0.12.6`, HS256) tied to a login session in PostgreSQL, authenticator app codes (TOTP), Google and GitHub login |
| Payments | **VNPay** v2.1.0 (HMAC-SHA512 signed checkout URL & callback) |
| Media Storage | **Amazon S3** behind **CloudFront** (AWS SDK 2.61.6), with signed links for videos |
| Email | **Spring Mail** (SMTP Gmail TLS) for OTP verification & password reset |
| Real-time Messaging | **Spring WebSocket + STOMP / SockJS** (`/ws`, `/sockjs/ws`) |
| Reporting / Export | **Apache POI 5.3.0** (`.xlsx` statistics export) |
| API Docs | **Springdoc OpenAPI 3.2.0** (`/swagger-ui.html`, `/v3/api-docs`) |

---

## Module & Feature Overview

| Module | Layer | Key Features |
|---|---|---|
| `common` (`OPEN`) | L0 | Auditing base entity, `ApiResponse` / `PageResponse`, `GlobalExceptionHandler`, `AuthEntryPointException`, JWT security filter/config, OpenAPI, CORS, WebSocket config |
| `payment` | L1 | VNPay web/mobile checkout URL generation, callback handling, payment persistence and expiry, payments of 0 without VNPay, `PaymentCompletedEvent` |
| `identity` | L1 | Login, register, email OTP verification & resend, Google OAuth2 (web/mobile), forgot/update password, user & student management |
| `media` | L2 | Public images and files on S3, private lecture videos with upload and watch links, a storage limit for all of them, removal of unused ones, binary download |
| `course` | L3 | Categories, courses, sections, lectures, quizzes, questions, answers, submission and admin review, search & suggestions, user profile with courses (`GET /api/v1/users/{id}`) |
| `order` | L4 | Shopping cart (`buy_later`), coupons with use limits, time-bounded promotions, orders with discounted prices, expiry of unpaid orders, best-sellers, `OrderCompletedEvent` |
| `review` | L5 | Course ratings & reviews, student CRUD, admin moderation (`PUBLISHED` / `UNPUBLISHED` / `UNDER_REVIEW`), star breakdown |
| `learning` | L6 | Course enrollments (event-driven + manual), lecture video progress, quiz completion, timestamped notes |
| `discussion` | L7 | Lecture Q&A threads, student/instructor answers, real-time STOMP WebSocket chat broadcast |
| `analytics` | L8 | Admin/instructor dashboard metrics, yearly/monthly revenue series, course revenue report, Excel `.xlsx` exports |
| `notification` | L8 | Notifications in the bell, in realtime and by email, their settings, and the account emails (`MailService`) |

---

## Standard API Conventions

### 1. JSON Naming (`snake_case`)
Global Jackson 3 configuration enforces `snake_case` across all REST request and response payloads:

```yaml
spring:
  jackson:
    property-naming-strategy: SNAKE_CASE
```

Java `record` / DTO fields use standard `camelCase` (`pageNumber`, `buyLater`, `orderId`); Jackson serializes and deserializes them as `snake_case` (`page_number`, `buy_later`, `order_id`).

### 2. Unified Response Envelope (`ApiResponse<T>`)
Source: [`ApiResponse.java`](../src/main/java/com/backend/elearning/common/response/ApiResponse.java)

All JSON REST endpoints return `ApiResponse<T>` with HTTP `200 OK`:

- **Success with data**:
  ```json
  {
    "status": "200",
    "message": "success",
    "data": {
      "id": 1,
      "title": "Spring Boot Masterclass"
    }
  }
  ```
- **Success with no content** (void create/update/delete):
  ```json
  {
    "status": "204",
    "message": "success",
    "data": null
  }
  ```
- **Error** (handled centrally by [`GlobalExceptionHandler`](../src/main/java/com/backend/elearning/common/exception/GlobalExceptionHandler.java) and [`AuthEntryPointException`](../src/main/java/com/backend/elearning/common/exception/AuthEntryPointException.java), returning HTTP `200 OK`):
  ```json
  {
    "status": "400",
    "message": "Course 99 not found",
    "data": "course_not_found"
  }
  ```

> **Note:** Three binary endpoints intentionally return raw `ResponseEntity<byte[]>` instead of `ApiResponse`:
> `GET /api/v1/medias/download`, `GET /api/v1/statistic/time/export`, and `GET /api/v1/statistic/course/export`.

### 3. Pagination (`PageResponse<T>`)
Source: [`PageResponse.java`](../src/main/java/com/backend/elearning/common/response/PageResponse.java)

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

### 4. Role-Based Access Control (RBAC)
Source: [`SecurityFilterChainConfig.java`](../src/main/java/com/backend/elearning/common/security/SecurityFilterChainConfig.java)

| Role Requirement | Protected Path Patterns |
|---|---|
| `ROLE_ADMIN` | `/api/v1/users/*`, `/api/v1/admin/category/*`, `/api/v1/admin/coupons/*`, `/api/v1/admin/reviews/*`, `/api/v1/admin/students/*`, `/api/v1/admin/orders/*`, `/api/v1/admin/courses/*/status/*` |
| `ROLE_INSTRUCTOR` or `ROLE_ADMIN` | `/api/v1/admin/courses/*`, `/api/v1/admin/lectures/*`, `/api/v1/admin/quizzes/*`, `/api/v1/admin/videos/*`, `/api/v1/statistic/*` |
| Any login | `/api/v1/notifications/*` |
| `ROLE_STUDENT` | `/api/v1/payments/*`, `/api/v1/orders`, `/api/v1/orders/*/status/*`, `/api/v1/orders/user`, `/api/v1/notes/*`, `/api/v1/learning-course/*`, `/api/v1/learning-lectures/*`, `/api/v1/learning-quizzes/*`, `/api/v1/carts/*` |
| Public (`permitAll`) | All other routes (e.g., `/api/v1/auth/**`, public catalog browsing, `/swagger-ui.html`, `/v3/api-docs`, `/ws`, `/sockjs/ws`) |
