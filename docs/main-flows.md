# Main Business Flows

End-to-end sequence and workflow diagrams covering every core capability of `elearning_api`.

---

## 1. Authentication, Registration & Google OAuth2

Supports standard email/password login (both `user` and `student` tables), student registration with SMTP OTP verification, password recovery, and Google OAuth2 (web authorization code & mobile profile exchange).

```mermaid
sequenceDiagram
    actor Client
    participant Auth as AuthenticationController
    participant Svc as AuthenticationService
    participant DB as User / Student Repos
    participant Mail as MailService (SMTP)
    participant Google as Google OAuth2 API
    participant JWT as JWTUtil

    alt Email & Password Login
        Client->>Auth: POST /api/v1/auth/login
        Auth->>Svc: login(email, password)
        Svc->>DB: lookup User or Student by email
        Svc->>Svc: AuthenticationManager.authenticate()
        Svc->>JWT: issueToken(email, role)
        JWT-->>Client: ApiResponse(token, user)
    else Student Registration & OTP Verification
        Client->>Auth: POST /api/v1/auth/register
        Auth->>Svc: register(request)
        Svc->>DB: save inactive Student + OTP + expiry
        Svc->>Mail: send verification code email
        Client->>Auth: POST /api/v1/auth/verify
        Auth->>Svc: verify(email, code)
        Svc->>DB: validate OTP & expiry, set active = true
        Svc-->>Client: ApiResponse("success")
    else Google OAuth2 (Web)
        Client->>Auth: POST /api/v1/auth/outbound/authentication?code=...
        Auth->>Svc: outboundAuthenticate(code)
        Svc->>Google: POST /token (RestClient)
        Google-->>Svc: ExchangeTokenResponse (access_token)
        Svc->>Google: GET /oauth2/v1/userinfo (RestClient)
        Google-->>Svc: OutboundUserResponse (email, name, picture)
        Svc->>DB: find or auto-create active Student
        Svc->>JWT: issueToken(email, ROLE_STUDENT)
        JWT-->>Client: ApiResponse(token, user)
    end
```

---

## 2. Course Authoring & Admin Publishing Workflow

Instructors upload media to Cloudinary, build course curriculum (`Course` → `Section` → `Lecture` / `Quiz` → `Question` → `Answer`), and submit courses for admin review.

```mermaid
flowchart LR
    M["Upload Media via MediaController (Cloudinary)"] --> C["Create Course (POST /api/v1/admin/courses)"]
    C --> S["Add Sections (POST /api/v1/admin/sections)"]
    S --> L["Add Lectures (POST /api/v1/admin/lectures)"]
    S --> Q["Add Quizzes (POST /api/v1/admin/quizzes)"]
    Q --> QN["Add Questions & Answers (POST /api/v1/admin/questions)"]
    L --> R["Status: UNDER_REVIEW"]
    QN --> R
    R --> A{"Admin Decision (PUT /api/v1/admin/courses/{id}/status)"}
    A -- "Approve" --> PUB["Status: PUBLISHED (visible in catalog search)"]
    A -- "Reject (+ reason)" --> UNPUB["Status: UNPUBLISHED (reason_refused stored)"]
```

---

## 3. Cart → Order → VNPay Checkout → Event-Driven Enrollment

Checkout uses **Spring Modulith's transactional outbox** (`event_publication`) to keep `payment` (L1), `order` (L4), and `learning` (L6) cleanly decoupled while ensuring reliable enrollment after payment confirmation.

```mermaid
sequenceDiagram
    actor Student
    participant Cart as CartController (order)
    participant Order as OrderController (order)
    participant Pay as PaymentController (payment)
    participant VNPay as VNPay Gateway
    participant Outbox as Outbox (event_publication)
    participant OL as PaymentCompletedEventListener (order)
    participant LL as OrderCompletedEventListener (learning)

    Student->>Cart: POST /api/v1/carts/add-to-cart/course/{courseId}
    Cart-->>Student: ApiResponse(CartListGetVM)

    Student->>Order: POST /api/v1/orders (coupon_code, order_details)
    Order->>Order: validate Coupon, compute discounted prices, save Order (PENDING)
    Order-->>Student: ApiResponse(order_id)

    Student->>Pay: POST /api/v1/payments/vn-pay (amount, bank_code, order_id)
    Pay->>Pay: HMAC-SHA512 sign parameters with VNPayConfig
    Pay-->>Student: ApiResponse(payment_url)

    Student->>VNPay: Complete payment in browser/mobile
    VNPay-->>Student: Redirect with vnp_ResponseCode

    Student->>Pay: GET /api/v1/payments/vn-pay-callback?vnp_ResponseCode=00
    Pay-->>Student: ApiResponse(VNPayResponse)

    Student->>Pay: POST /api/v1/payments/vn-pay-success (PaymentPostVM)
    Pay->>Pay: Save Payment (scalar order_id)
    Pay->>Outbox: Publish PaymentCompletedEvent(orderId, studentEmail, amount)
    Pay-->>Student: ApiResponse(204, success)

    Outbox-->>OL: @ApplicationModuleListener PaymentCompletedEvent
    OL->>OL: Update Order.status = SUCCESS
    OL->>Outbox: Publish OrderCompletedEvent(orderId, studentEmail, courseIds)

    Outbox-->>LL: @ApplicationModuleListener OrderCompletedEvent
    LL->>LL: Create LearningCourse enrollments (idempotent)
```

---

## 4. Student Learning Progress, Notes & Course Reviews

1. **My Learning**: `GET /api/v1/learning-course/student` returns enrolled courses with completion percentage computed from `LearningLecture` + `LearningQuiz` counts against total course curriculum items and any existing student `Review`.
2. **Track Video Lecture**: `POST /api/v1/learning-lectures` records `watching_second`, `finished`, and `access_time`.
3. **Track Quiz**: `POST /api/v1/learning-quizzes` marks a quiz `finished` and updates `access_time`.
4. **Timestamped Notes**: Students create, update, delete, and filter lecture notes by section (`/api/v1/notes/section/{sectionId}`) or course (`/api/v1/notes/course/{courseId}`).
5. **Course Reviews**: Students submit/update reviews (`POST/PUT /api/v1/reviews`). Admins moderate via `PUT /api/v1/admin/reviews/{id}/status`. Public search `GET /api/v1/reviews/search/{courseId}` returns `PageableDataReview` including 1-star to 5-star percentage breakdowns.

---

## 5. Virtual Classroom, Exercises & Submissions

```mermaid
flowchart TD
    CL["Classroom (per Course)"] --> MT["Meetings (schedule code, start/end time)"]
    CL --> RF["References & Downloadable ReferenceFiles"]
    CL --> EX["Exercises (deadline) & ExerciseFiles"]
    EX --> SUB["StudentExercise (file submission & submitted_time)"]
    CL --> REV["ReviewClassroom (student ratings)"]
```

- Instructors create classrooms, schedule meetings, attach references/files, and publish exercises with deadlines.
- Students download reference/exercise attachments, submit solutions via `/api/v1/student-exercises`, view their submission or class submission list, and post classroom reviews.

---

## 6. Lecture Q&A & Real-Time WebSocket Messaging

1. **REST Persistence**:
   - Students post questions on lectures (`POST /api/v1/question-lecture`) and query threads by lecture, section, or course.
   - Students reply via `/api/v1/student-answer`; instructors/admins reply via `/api/v1/user-answer`.
2. **Real-Time Broadcast (STOMP / SockJS)**:
   - Clients connect to `/ws` (plain WebSocket) or `/sockjs/ws` (SockJS fallback).
   - Clients subscribe to `/topic/questions/{questionId}`.
   - Sending a message to `/app/chat/{questionId}` invokes [`MessageController`](../src/main/java/com/backend/elearning/discussion/controller/MessageController.java), which broadcasts the `AnswerLecture` payload to `/topic/questions/{questionId}`.

```mermaid
sequenceDiagram
    actor Sender
    actor Sub as Subscribers
    participant Broker as STOMP Broker (/topic)
    participant MC as MessageController

    Sub->>Broker: SUBSCRIBE /topic/questions/{questionId}
    Sender->>MC: SEND /app/chat/{questionId} (AnswerLecture)
    MC->>Broker: convertAndSend("/topic/questions/{questionId}", message)
    Broker-->>Sub: Broadcast AnswerLecture
```

---

## 7. Role-Scoped Analytics Dashboard & Excel Exports

`StatisticService` dynamically scopes queries based on the authenticated user's `ERole`:

| Endpoint | `ROLE_ADMIN` | `ROLE_INSTRUCTOR` |
|---|---|---|
| `GET /api/v1/statistic/dashboard` | Global total orders, reviews, courses, students | Instructor-scoped totals via `OrderDetailService`, `ReviewService`, `CourseService`, `LearningCourseService` |
| `GET /api/v1/statistic/time` | Global revenue from `PaymentService` (`payment` table) by year/month | Instructor revenue from `OrderDetailService` (`order_detail` table) by year/month |
| `GET /api/v1/statistic/course` | All courses revenue in date range | Instructor courses revenue in date range |
| `POST /api/v1/statistic/time/export` | Generates Apache POI `.xlsx` byte stream | Same format (`byte[]`, not wrapped in `ApiResponse`) |
| `POST /api/v1/statistic/course/export` | Generates Apache POI `.xlsx` byte stream | Same format (`byte[]`, not wrapped in `ApiResponse`) |

---

## 8. Media Upload & Binary File Download

- **Upload / Replace** (`POST /api/v1/medias`, `PUT /api/v1/medias/{id}`): Uploads `MultipartFile` to Cloudinary with `resource_type: auto`. For `video` uploads, extracts and returns video `duration`.
- **Get URL** (`GET /api/v1/medias/{id}`): Generates the Cloudinary delivery URL.
- **Delete** (`DELETE /api/v1/medias/{id}`): Removes the asset from Cloudinary by `public_id`.
- **Binary Download** (`GET /api/v1/medias/download?fileUrl=...&fileName=...`): Fetches file bytes via Spring `RestClient` and streams `application/octet-stream` directly as `ResponseEntity<byte[]>`.
