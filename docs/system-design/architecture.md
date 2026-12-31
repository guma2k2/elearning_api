# Architecture — Spring Modulith 2.2 Modular Monolith

`elearning_api` is organized as a **strictly acyclic 11-module Modular Monolith** powered by **Spring Modulith 2.2.0** on **Spring Boot 4.2.1** and **Java 25 (Virtual Threads)**.

---

## Module Dependency Diagram

Solid arrows represent direct downward dependencies through public `service/`, `api/`, or `model/` contracts (`@NamedInterface`). Dashed arrows represent asynchronous domain events delivered via Spring Modulith's transactional outbox (`@ApplicationModuleListener`).

```mermaid
flowchart TD
    common["common (OPEN): config, constant, entity, exception, response, security, util, validation"]

    notification["notification (L8): Bell, Realtime & Email"]
    media["media (L2): S3 Storage & Videos"]
    payment["payment (L3): VNPay & SePay"]

    identity["identity (L1): Auth, User, Student"]
    course["course (L3): Catalog & Curriculum"]
    order["order (L4): Cart, Coupon, Promotion, Order"]

    review["review (L5): Course Reviews"]

    learning["learning (L6): Progress & Notes"]
    discussion["discussion (L7): Q&A & WebSocket"]

    analytics["analytics (L8): Dashboard & Exports"]

    media --> identity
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

    payment -. "PaymentCompletedEvent, PaymentFailedEvent, PaymentReviewEvent" .-> order
    order -. "OrderCompletedEvent" .-> learning
    order -. "OrderCompletedEvent" .-> notification
    payment -. "RefundRequiredEvent, PaymentReviewStartedEvent, TransactionUnmatchedEvent" .-> notification
    course -. "CourseReviewedEvent" .-> notification
    discussion -. "QuestionCreatedEvent, AnswerCreatedEvent" .-> notification
    identity -. "account emails" .-> notification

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

---

## Layer & Boundary Matrix

| Level | Module | Allowed Dependencies | Public Interfaces |
|---|---|---|---|
| L0 | `common` | *(OPEN module — accessible by all)* | `config`, `constant`, `entity`, `exception`, `response`, `security`, `util`, `validation` |
| L1 | `identity` | `common :: **` | `api` (account events), `controller`, `service`, `model` |
| L2 | `media` | `common :: **`, `identity :: **` | `controller`, `service` (`VideoUsage`, implemented by `course`, and `MediaUsage`, implemented by `course`, `review`, `learning` and `discussion`), `model` |
| L3 | `course` | `common :: **`, `identity :: **`, `media :: **` | `api` (`CourseReviewedEvent`), `controller`, `service`, `model` |
| L3 | `payment` | `common :: **`, `identity :: **` | `api` (`PaymentCompletedEvent`, `PaymentFailedEvent`, `PaymentReviewEvent`, `BankTransferReceivedEvent`, `RefundRequiredEvent`, `PaymentReviewStartedEvent`, `TransactionUnmatchedEvent`), `controller`, `service`, `model` |
| L4 | `order` | `common :: **`, `identity :: **`, `course :: **`, `payment :: **` | `api` (`OrderCompletedEvent`, `DailyRevenueDto`, `CourseRevenueDto`), `controller`, `service`, `model` |
| L5 | `review` | `common :: **`, `identity :: **`, `course :: **`, `order :: **`, `media :: **` | `controller`, `service`, `model` |
| L6 | `learning` | `common :: **`, `identity :: **`, `course :: **`, `order :: **`, `review :: **`, `media :: **` | `controller`, `service`, `model` |
| L7 | `discussion` | `common :: **`, `identity :: **`, `course :: **`, `order :: **`, `learning :: **`, `media :: **` | `api` (`QuestionCreatedEvent`, `AnswerCreatedEvent`, `DiscussionPost`), `controller`, `service`, `model` |
| L8 | `analytics` | `common :: **`, `identity :: **`, `course :: **`, `order :: **`, `review :: **`, `learning :: **` | `controller`, `service`, `model` |
| L8 | `notification` | `common :: **`, `identity :: **`, `course :: **`, `order :: **`, `payment :: **`, `discussion :: **` | `controller`, `service`, `model` |

---

## Standard Module Package Layout

Every business module under `src/main/java/com/backend/elearning/<module>/` follows the same structure:

```text
<module>/
├── package-info.java          # @ApplicationModule(displayName, allowedDependencies)
├── api/                       # @NamedInterface("api") — Domain events & cross-module DTO records
│   └── package-info.java
├── controller/                # @NamedInterface("controller") — Thin REST / WebSocket controllers
│   └── package-info.java
├── service/                   # @NamedInterface("service") — Public service & facade interfaces
│   └── package-info.java
├── model/                     # @NamedInterface("model") — Entities, enums & request/response DTOs
│   └── package-info.java
└── internal/                  # Encapsulated! Never imported by other modules
    ├── *Repository.java       # Spring Data JPA repositories
    ├── *ServiceImpl.java      # Service implementations
    ├── *Specifications.java   # JPA Specification builders
    ├── *EventListener.java    # @ApplicationModuleListener handlers
    └── *Config / *Utils       # Module-private configs (S3Config, VNPayConfig, SePayConfig)
```

### Encapsulation Rules
1. **No cyclic module dependencies** — strictly enforced downward from L8 to L0.
2. **No `internal/` leakage** — cross-module calls always go through public `service/` facades or domain events in `api/`.
3. **Scalar references for upward links** — `payment.model.Payment` stores scalar `orderId` (not `Order`) and `studentId`; `identity.model.User` does not hold `List<Course>`; `course.model.Course` does not hold `List<Review>`, `List<LearningCourse>`, or `Set<Promotion>`.
4. **Join table ownership** — `Promotion` (`order`, L4) owns the `course_promotion` `@JoinTable` pointing downward to `Course` (`course`, L3).

---

## Event-Driven Outbox Pattern

With `spring-modulith-starter-jpa`, domain events published via `ApplicationEventPublisher` inside a `@Transactional` method are recorded in Spring Modulith's **`event_publication`** table and dispatched reliably after commit to `@ApplicationModuleListener` consumers:

1. `payment`: `PaymentOutcome.complete(...)` ends a payment of every gateway and publishes `PaymentCompletedEvent(orderId, amount)`.
2. `order`: `PaymentCompletedEventListener.on(PaymentCompletedEvent)` marks `Order.status = SUCCESS`, removes the courses from the cart, and publishes `OrderCompletedEvent(orderId, studentId, courseIds)`.
3. `learning`: `OrderCompletedEventListener.on(OrderCompletedEvent)` creates `LearningCourse` enrollments for each `courseId` if not already enrolled.

`PaymentFailedEvent` and `PaymentReviewEvent` update the `failure_code` of the order in the same way. `payment` also uses the outbox itself: the SePay webhook only saves the transfer and publishes `BankTransferReceivedEvent`, and its order is found afterwards. `PurchaseEventRetry` (`order`) runs all these events again when they failed.

**Notifications:** `notification` listens to the events of the other modules, and none of them depends on it. `NotificationRecorder` saves one row for each recipient and publishes `NotificationSavedEvent` for each new row, which `NotificationPusher` and `NotificationMailer` then send. Its listeners use `Propagation.NOT_SUPPORTED`: a listener with a transaction holds one database connection while it needs a second one to complete its event, so an event for many admins would use up the connection pool.

**Size of an event:** `event_publication.serialized_event` holds 255 characters. Events contain only ids, enums and amounts, because a longer one would make the action that publishes it fail.

**Locks:** always the student first, then the payment, then its `payment_transaction` rows.

---

## Virtual Threads & Concurrency

Virtual threads are enabled globally in [`application.yml`](../../src/main/resources/application.yml):

```yaml
spring:
  threads:
    virtual:
      enabled: true
```

Blocking I/O (JDBC, SMTP, S3 uploads, Google OAuth2 via `RestClient`) executes cleanly on virtual threads without platform-thread pinning (`0` `synchronized` blocks exist in the codebase).

---

## Automated Architecture Verification

[`ModulithStructureTest`](../../src/test/java/com/backend/elearning/ModulithStructureTest.java) runs as part of the Maven test suite:

- `ApplicationModules.of(ElearningApplication.class).verify()` — fails the build on any cycle, undeclared module dependency, or access to another module's `internal/` package.
- `new Documenter(modules)` — auto-generates PlantUML component diagrams and AsciiDoc module canvases in `target/spring-modulith-docs/`.

Run verification with:

```powershell
.\mvnw.cmd test "-Dtest=ModulithStructureTest"
```
