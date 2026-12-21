# Entity Relationship Diagrams (ERD) & Database Schema

All 33 JPA entities, 2 `@ManyToMany` join tables (`category_topic`, `course_promotion`), and Spring Modulith's outbox table (`event_publication`) grouped into 4 readable domain diagrams.

> Most business entities extend `AbstractAuditEntity` (`created_at`, `updated_at`, `created_by`, `updated_by`) defined in [`AbstractAuditEntity.java`](../src/main/java/com/backend/elearning/common/entity/AbstractAuditEntity.java).

---

## 1. Identity & Course Catalog

Covers `identity` (`user`, `student`) and `course` (`category`, `topic`, `category_topic`, `course`, `section`, `lecture`, `quiz`, `question`, `answer`).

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

    topic {
        int id PK
        varchar name UK "max 40"
        varchar description
        boolean publish
    }

    category_topic {
        int topic_id FK
        int category_id FK
    }

    course {
        bigint id PK
        varchar title UK "NOT NULL, max 60"
        varchar slug
        varchar headline
        text description
        varchar image_id
        varchar level "ELevel"
        boolean free
        varchar status "CourseStatus"
        varchar reason_refused
        bigint price
        bigint user_id FK
        int topic_id FK
        int category_id FK
    }

    section {
        bigint id PK
        varchar title
        float number
        varchar objective
        bigint course_id FK
    }

    lecture {
        bigint id PK
        varchar title "NOT NULL, max 80"
        float number
        varchar video_id
        varchar lecture_details
        int duration "seconds"
        bigint section_id FK
    }

    quiz {
        bigint id PK
        varchar title
        float number
        varchar description
        bigint section_id FK
    }

    question {
        bigint id PK
        varchar title
        bigint quiz_id FK
    }

    answer {
        bigint id PK
        varchar answer_text
        varchar reason
        boolean correct
        bigint question_id FK
    }

    category ||--o{ category : "parent of"
    topic ||--o{ category_topic : "categorized in"
    category ||--o{ category_topic : "contains"
    user ||--o{ course : "instructs"
    category ||--o{ course : "classifies"
    topic ||--o{ course : "tags"
    course ||--o{ section : "has"
    section ||--o{ lecture : "contains"
    section ||--o{ quiz : "contains"
    quiz ||--o{ question : "has"
    question ||--o{ answer : "has"
```

---

## 2. Commerce, Promotions & Payment

Covers `order` (`cart`, `coupon`, `promotion`, `course_promotion`, `orders`, `order_detail`), `payment` (`payment`), and Spring Modulith's transactional outbox (`event_publication`).

> `payment.order_id` is stored as a **scalar foreign key column** (no JPA object reference to `orders`) to keep `payment` (L1) decoupled from `order` (L4).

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
        bigint student_id FK
        bigint course_id FK
        boolean buy_later
    }

    coupon {
        bigint id PK
        int discount_percent
        varchar code UK
        timestamp start_time
        timestamp end_time
    }

    promotion {
        bigint id PK
        varchar name
        int discount_percent "NOT NULL"
        timestamp start_time "NOT NULL"
        timestamp end_time "NOT NULL"
    }

    course_promotion {
        bigint promotion_id FK
        bigint course_id FK
    }

    orders {
        bigint id PK
        bigint student_id FK
        bigint coupon_id FK
        varchar status "EOrderStatus"
        varchar reason_failed
    }

    order_detail {
        bigint id PK
        bigint order_id FK
        bigint course_id FK
        bigint price
    }

    payment {
        bigint id PK
        bigint amount
        varchar bank_code
        varchar bank_tran_no
        varchar card_type
        timestamp pay_date
        bigint order_id "scalar ref to orders.id"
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
```

---

## 3. Learning, Notes, Reviews & Discussion

Covers `learning` (`learning_course`, `learning_lecture`, `learning_quiz`, `note`), `review` (`review`), and `discussion` (`question_lecture`, `student_answer`, `user_answer`).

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
        varchar content
        int rating_star
        varchar reason_refused
        varchar status "ReviewStatus"
        bigint course_id FK
        bigint student_id FK
    }

    question_lecture {
        bigint id PK
        varchar title
        varchar description
        bigint lecture_id FK
        bigint student_id FK
    }

    student_answer {
        bigint id PK
        varchar content
        bigint question_lecture_id FK
        bigint student_id FK
    }

    user_answer {
        bigint id PK
        varchar content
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
```

---

## 4. Virtual Classroom

Covers `classroom` (`classroom`, `meeting`, `reference`, `reference_file`, `exercise`, `exercise_file`, `student_exercise`, `review_classroom`).

```mermaid
erDiagram
    course {
        bigint id PK
    }

    student {
        bigint id PK
    }

    classroom {
        bigint id PK
        varchar name
        varchar image
        varchar description
        bigint course_id FK
    }

    meeting {
        bigint id PK
        varchar code
        timestamp start_time
        timestamp end_time
        bigint classroom_id FK
    }

    reference {
        bigint id PK
        varchar description
        bigint classroom_id FK
    }

    reference_file {
        bigint id PK
        varchar file_name
        varchar file_url
        bigint reference_id FK
    }

    exercise {
        bigint id PK
        varchar title
        varchar description
        timestamp submission_deadline
        bigint classroom_id FK
    }

    exercise_file {
        bigint id PK
        varchar file_name
        varchar file_url
        bigint exercise_id FK
    }

    student_exercise {
        bigint id PK
        varchar file_name
        varchar file_url
        boolean submitted
        timestamp submitted_time
        bigint student_id FK
        bigint exercise_id FK
    }

    review_classroom {
        bigint id PK
        varchar content
        int rating_star
        boolean status
        bigint classroom_id FK
        bigint student_id FK
    }

    course ||--o{ classroom : "hosts"
    classroom ||--o{ meeting : "schedules"
    classroom ||--o{ reference : "provides"
    reference ||--o{ reference_file : "attaches"
    classroom ||--o{ exercise : "assigns"
    exercise ||--o{ exercise_file : "attaches"
    exercise ||--o{ student_exercise : "receives"
    student ||--o{ student_exercise : "submits"
    classroom ||--o{ review_classroom : "rated by"
    student ||--o{ review_classroom : "writes"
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
| `EOrderStatus` | `order` | `PENDING`, `SUCCESS`, `FAILURE` |
| `ReviewStatus` | `review` | `PUBLISHED`, `UNPUBLISHED`, `UNDER_REVIEW` |
