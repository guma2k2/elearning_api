# Entity Relationship Diagrams (ERD) & Database Schema

All 24 JPA entities, the `@ManyToMany` join table `course_promotion`, and Spring Modulith's outbox table (`event_publication`) grouped into 3 readable domain diagrams.

> Most business entities extend `AbstractAuditEntity` (`created_at`, `updated_at`, `created_by`, `updated_by`) defined in [`AbstractAuditEntity.java`](../../src/main/java/com/backend/elearning/common/entity/AbstractAuditEntity.java).

---

## 1. Identity & Course Catalog

Covers `identity` (`user`, `student`) and `course` (`category`, `course`, `section`, `lecture`, `quiz`, `question`, `answer`).

```mermaid
erDiagram
    user {
        bigint id PK
        varchar email UK "max 50"
        varchar password
        varchar first_name "max 20"
        varchar last_name "max 20"
        varchar headline "max 50"
        varchar gender "EGender"
        boolean active
        varchar photo
        date date_of_birth
        varchar role "ERole"
    }

    student {
        bigint id PK
        varchar email UK "max 50"
        varchar password "NOT NULL"
        varchar first_name "max 20"
        varchar last_name "max 20"
        varchar gender "EGender"
        boolean active
        varchar photo
        date date_of_birth
        varchar verification_code
        timestamp verification_expiration
    }

    category {
        int id PK
        varchar name UK "max 40"
        varchar description
        boolean publish
        int parent_id FK "self-referencing"
    }

    course {
        bigint id PK
        varchar title UK "NOT NULL, max 60"
        varchar slug UK
        varchar headline
        text description
        varchar image_id
        varchar level "ELevel"
        boolean free
        varchar status "CourseStatus"
        varchar reason_refused
        bigint price
        timestamp content_updated_at "last content edit"
        timestamp reviewed_at "last approval or recheck"
        bigint user_id FK
        int category_id FK
    }

    section {
        bigint id PK
        varchar title
        float number
        varchar objective
        timestamp deleted_at "hidden when set"
        bigint course_id FK
    }

    lecture {
        bigint id PK
        varchar title "NOT NULL, max 80"
        float number
        uuid video_id FK
        text lecture_details
        int duration "seconds"
        timestamp deleted_at "hidden when set"
        bigint section_id FK
    }

    media {
        uuid id PK "also the file name on S3"
        varchar type "VIDEO, IMAGE, FILE"
        bigint uploaded_by FK "videos only, null after the account is deleted"
        varchar file_name "videos only"
        varchar content_type
        bigint size_bytes
        timestamp uploaded_at "videos only, null: not ready"
        timestamp unused_since "null: in use"
        timestamp deleted_at "being deleted"
    }

    quiz {
        bigint id PK
        varchar title
        float number
        text description
        timestamp deleted_at "hidden when set"
        bigint section_id FK
    }

    question {
        bigint id PK
        text title
        varchar type "QuestionType, NOT NULL"
        bigint quiz_id FK
    }

    answer {
        bigint id PK
        text answer_text
        text reason
        boolean correct
        bigint question_id FK
    }

    category ||--o{ category : "parent of"
    user ||--o{ course : "instructs"
    category ||--o{ course : "classifies"
    course ||--o{ section : "has"
    section ||--o{ lecture : "contains"
    media |o--o{ lecture : "video shown in"
    user |o--o{ media : "uploads videos"
    section ||--o{ quiz : "contains"
    quiz ||--o{ question : "has"
    question ||--o{ answer : "has"
```

---

## 2. Commerce, Promotions & Payment

Covers `order` (`cart`, `coupon`, `promotion`, `course_promotion`, `orders`, `order_detail`), `payment` (`payment`, `payment_transaction`), and Spring Modulith's transactional outbox (`event_publication`).

> `payment.order_id` is stored as a **scalar column** (no JPA object reference to `orders`) to keep `payment` (L3) decoupled from `order` (L4). `student_id`, `reviewed_by` and `handled_by` are plain ids too.
>
> `orders` and `payment` have UUIDv7 ids, created by the server. All other tables use numbers.

```mermaid
erDiagram
    student {
        bigint id PK
    }

    course {
        bigint id PK
    }

    cart {
        bigint id PK
        bigint student_id FK "UK with course_id"
        bigint course_id FK
        boolean buy_later
    }

    coupon {
        bigint id PK
        int discount_percent "1 to 100"
        varchar code UK "upper case"
        int max_uses "null = no limit"
        timestamp start_time
        timestamp end_time
    }

    promotion {
        bigint id PK
        varchar name
        int discount_percent "NOT NULL, 1 to 100"
        timestamp start_time "NOT NULL"
        timestamp end_time "NOT NULL"
    }

    course_promotion {
        bigint promotion_id FK
        bigint course_id FK
    }

    orders {
        uuid id PK
        bigint student_id FK
        bigint coupon_id FK
        varchar status "EOrderStatus"
        varchar reason_failed "admins only"
        varchar failure_code "EFailureCode, null unless FAILURE"
        timestamp completed_at "Vietnam time, null until SUCCESS"
    }

    order_detail {
        bigint id PK
        uuid order_id FK
        bigint course_id FK
        bigint price "original price"
        bigint final_price "after promotion and coupon"
        boolean already_owned "the student already had the course, so it is not a sale"
    }

    payment {
        uuid id PK
        bigint amount
        varchar bank_code
        varchar bank_tran_no
        varchar card_type
        timestamp pay_date
        uuid order_id "scalar ref to orders.id"
        varchar status "EPaymentStatus"
        varchar method "EPaymentMethod, null until paid"
        varchar payment_code UK "null until the first QR code"
        bigint student_id "scalar ref to student.id"
        varchar txn_ref UK
        bigint refund_amount "null = nothing to refund"
        timestamp refunded_at
        timestamp expires_at "null = nothing to pay"
        timestamp link_created_at "first VNPay link"
        timestamp result_at "result from VNPay"
        timestamp last_check_at
        int check_count
        varchar review_reason "EReviewReason"
        timestamp reviewed_at
        bigint reviewed_by "admin"
    }

    payment_transaction {
        bigint id PK
        varchar provider "EPaymentMethod, UK with provider_transaction_id"
        varchar provider_transaction_id
        uuid payment_id FK "null = unknown"
        bigint amount
        text content
        varchar reference_code
        timestamp paid_at
        varchar status "ETransactionStatus"
        varchar reason "ETransactionReason"
        timestamp received_at
        bigint handled_by "admin"
    }

    event_publication {
        uuid id PK
        varchar event_type
        varchar listener_id
        text serialized_event
        timestamp publication_date
        timestamp completion_date
    }

    student ||--o{ cart : "adds to"
    course ||--o{ cart : "in"
    promotion ||--o{ course_promotion : "applies to"
    course ||--o{ course_promotion : "discounted by"
    student ||--o{ orders : "places"
    coupon ||--o{ orders : "applied to"
    orders ||--o{ order_detail : "contains"
    course ||--o{ order_detail : "purchased in"
    orders ||..o| payment : "paid via order_id"
    payment |o--o{ payment_transaction : "receives"
```

---

## 3. Learning, Notes, Reviews & Discussion

Covers `learning` (`learning_course`, `learning_lecture`, `learning_quiz`, `note`), `review` (`review`), `discussion` (`question_lecture`, `student_answer`, `user_answer`), and `notification` (`notification`).

```mermaid
erDiagram
    student {
        bigint id PK
    }

    user {
        bigint id PK
    }

    course {
        bigint id PK
    }

    lecture {
        bigint id PK
    }

    quiz {
        bigint id PK
    }

    learning_course {
        bigint id PK
        bigint student_id FK
        bigint course_id FK
    }

    learning_lecture {
        bigint id PK
        bigint student_id FK
        bigint lecture_id FK
        timestamp access_time
        int watching_second
        boolean finished
    }

    learning_quiz {
        bigint id PK
        bigint student_id FK
        bigint quiz_id FK
        timestamp access_time
        boolean finished
    }

    note {
        bigint id PK
        bigint lecture_id FK
        bigint student_id FK
        varchar content "max 500"
        int time "video second"
    }

    review {
        bigint id PK
        text content "max 2000"
        int rating_star
        varchar reason_refused "null once approved"
        varchar status "ReviewStatus"
        bigint course_id FK
        bigint student_id FK "UK with course_id"
    }

    notification {
        bigint id PK
        bigint student_id FK "either this or user_id"
        bigint user_id FK "either this or student_id"
        varchar type "NotificationType"
        varchar event_key "unique for each account"
        jsonb data
        boolean in_app "false when only emailed"
        timestamp read_at "null means unread"
    }

    question_lecture {
        bigint id PK
        varchar title
        text description "max 5000"
        bigint lecture_id FK
        bigint student_id FK
    }

    student_answer {
        bigint id PK
        text content "max 5000"
        bigint question_lecture_id FK
        bigint student_id FK
    }

    user_answer {
        bigint id PK
        text content "max 5000"
        bigint question_lecture_id FK
        bigint user_id FK
    }

    student ||--o{ learning_course : "enrolled in"
    course ||--o{ learning_course : "has enrollment"
    student ||--o{ learning_lecture : "watches"
    lecture ||--o{ learning_lecture : "tracked by"
    student ||--o{ learning_quiz : "attempts"
    quiz ||--o{ learning_quiz : "tracked by"
    student ||--o{ note : "writes"
    lecture ||--o{ note : "annotated by"
    student ||--o{ review : "authors"
    course ||--o{ review : "reviewed by"
    student ||--o{ question_lecture : "asks"
    lecture ||--o{ question_lecture : "discussed in"
    question_lecture ||--o{ student_answer : "replied by student"
    student ||--o{ student_answer : "posts"
    question_lecture ||--o{ user_answer : "replied by instructor"
    user ||--o{ user_answer : "posts"
    student |o--o{ notification : "receives"
    user |o--o{ notification : "receives"
```

---

## Enum Reference

| Enum | Module | Values |
|---|---|---|
| `ERole` | `identity` | `ROLE_ADMIN`, `ROLE_INSTRUCTOR`, `ROLE_STUDENT` |
| `EGender` | `identity` | `MALE`, `FEMALE` |
| `CourseStatus` | `course` | `PUBLISHED`, `UNPUBLISHED`, `UNDER_REVIEW` |
| `ELevel` | `course` | `Beginner`, `Intermediate`, `Expert`, `AllLevel` |
| `ECurriculumType` | `course` | `lecture`, `quiz` |
| `SearchOperation` | `course` | `EQUALITY`, `NEGATION`, `GREATER_THAN`, `LESS_THAN`, `LIKE`, `STARTS_WITH`, `ENDS_WITH`, `CONTAINS` |
| `EMediaType` | `media` | `VIDEO`, `IMAGE`, `FILE` |
| `EOrderStatus` | `order` | `PENDING`, `SUCCESS`, `FAILURE` |
| `EFailureCode` | `order` | `PAYMENT_FAILED`, `EXPIRED`, `REPLACED`, `CANCELLED_BY_ADMIN`, `UNDER_REVIEW` |
| `ECartAvailability` | `order` | `AVAILABLE`, `OWNED`, `NOT_ON_SALE` (calculated, not stored) |
| `EPaymentStatus` | `payment` | `PENDING`, `COMPLETED`, `FAILED` |
| `EPaymentMethod` | `payment` | `VNPAY`, `SEPAY` |
| `EReviewReason` | `payment` | `SUSPECTED_FRAUD`, `REVERSED`, `AMOUNT_MISMATCH`, `NO_ANSWER` |
| `ETransactionStatus` | `payment` | `RECEIVED`, `APPLIED`, `MISMATCHED`, `UNMATCHED`, `CLOSED` |
| `ETransactionReason` | `payment` | `NO_CODE`, `ALREADY_PAID`, `PROCESSING_FAILED` (calculated, not stored) |
| `ReviewStatus` | `review` | `PUBLISHED`, `UNPUBLISHED`, `UNDER_REVIEW` |
