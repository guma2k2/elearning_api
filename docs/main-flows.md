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

### Login with Google Authenticator (MFA)

Students and staff can protect their login with the 6-digit codes of Google Authenticator or a compatible app. It is optional and off by default. The full rules are in [spec 007](./specs/007-totp-mfa.md).

Every login (password, Google or GitHub) of an account with MFA on has two steps. No session exists before the code is accepted.

```mermaid
sequenceDiagram
    actor Client
    participant Login as Password / Google / GitHub login
    participant Mfa as MfaLoginService
    participant Totp as TotpService
    participant Redis
    participant DB as PostgreSQL

    Client->>Login: Log in as usual
    Login->>Login: Check the password, or the Google or GitHub account
    Login->>Mfa: MFA is on
    Mfa->>Redis: Save a challenge for 5 minutes
    Mfa-->>Client: ApiResponse(mfa_required = true, challenge_id), without token and user

    Client->>Mfa: POST /api/v1/auth/mfa/verify (challenge_id, code)
    Mfa->>Redis: Find the challenge and count the attempt (5 per 15 minutes)
    Mfa->>Totp: finishLogin
    Totp->>DB: Lock the account and check that it has not changed since step 1
    Totp->>Totp: Check that the code is correct and newer than the last used one
    Totp->>Redis: Delete the challenge, so it works only once
    Totp->>DB: Save the used code's time step and the new session
    Totp-->>Client: ApiResponse(token, user, mfa_required = false)
```

**Settings** (logged-in accounts)

1. **Status**: `GET /api/v1/mfa/totp` returns `enabled`.
2. **Set up**: `POST /api/v1/mfa/totp/setup` with `current_password` returns a new `secret` and `otpauth_uri`. The website draws the QR code from `otpauth_uri`. Logins do not ask for a code yet.
3. **Confirm**: `POST /api/v1/mfa/totp/confirm` with a `code` within 15 minutes turns MFA on. It ends the account's other sessions and publishes `MfaEnabledEvent`, so the owner gets an email.
4. **Turn off**: `POST /api/v1/mfa/totp/disable` with `current_password` and `code` deletes the secret. Sessions stay.

**Lost phone**: there are no recovery codes. After checking who is asking, an admin removes the MFA with `DELETE /api/v1/admin/students/{id}/mfa` or `DELETE /api/v1/admin/users/{id}/mfa`. This ends all sessions of the account. The admin lists show `mfa_enabled` for each account.

**Good to know**

- Secrets are stored encrypted with `MFA_ENCRYPTION_KEY`.
- A password reset or change, an email change and a status change leave MFA on.
- When Redis is down, accounts with MFA cannot log in. The code is never skipped.

### Password requirements and login lockout

Admins set the requirements for new passwords and the lockout after failed logins. Each group is one row of JSON in the table `setting` and applies from the next request. A group without a row has the default values. The full rules are in [spec 008](./specs/008-system-settings.md).

| Group | Admin API (`GET` and `PUT`) | Default | When turned off |
|---|---|---|---|
| `PASSWORD_POLICY` | `/api/v1/admin/settings/password-policy` | 8 to 64 characters of any type | At least 8 characters and at most 72 bytes |
| `ACCOUNT_LOCKOUT` | `/api/v1/admin/settings/account-lockout` | 10 failures lock the email for 15 minutes | The `login` rate limit, 10 per 15 minutes |

**New passwords**: registration, reset, own password changes and passwords set by an admin all go through `PasswordPolicyService`. A password that does not meet the requirements returns `password_policy_violated`. It is checked first, so it uses up no code request, attempt or reset token. Generated passwords follow the policy too. The website reads the requirements from the public `GET /api/v1/auth/password-policy`.

**Password login with lockout on**

```mermaid
sequenceDiagram
    actor Client
    participant Auth as AuthenticationService
    participant Lock as LoginLockService
    participant Redis
    participant DB as PostgreSQL

    Client->>Auth: POST /api/v1/auth/login
    Auth->>Lock: attempt(email)
    Lock->>DB: Read the lockout settings
    Lock->>Redis: Stop if locked, otherwise count the attempt
    alt The email is locked
        Lock-->>Client: account_locked, without checking the password
    else The login is refused
        Lock->>Auth: Check the password and the account status
        Lock->>Redis: Lock the email if this was the last allowed failure
        Lock-->>Client: auth_error, account_not_verified, account_disabled or account_locked
    else The login continues
        Lock->>Auth: Check the password, then create the session or the MFA challenge
        Lock->>Redis: Remove the count and the lock
        Lock-->>Client: ApiResponse(token, user) or ApiResponse(mfa_required = true, challenge_id)
    end
```

**Unlocking**: a lock ends by itself. A password reset, an own password change and a new password from an admin remove it at once. An admin can also remove it with `DELETE /api/v1/admin/students/{id}/login-lock` or `DELETE /api/v1/admin/users/{id}/login-lock`.

**Good to know**

- Emails without an account are counted and locked like real ones.
- A lock does not affect sessions, Google and GitHub logins, or MFA codes.
- When Redis is down, the lockout is skipped. The password requirements still apply.

---

## 2. Course Authoring & Admin Publishing Workflow

Instructors upload images and videos to S3 (section 7), build course curriculum (`Course` → `Section` → `Lecture` / `Quiz` → `Question` → `Answer`), and submit courses for admin review.

```mermaid
flowchart LR
    M["Upload images and videos (S3)"] --> C["Create Course (POST /api/v1/admin/courses)"]
    C --> S["Add Sections (POST /api/v1/admin/sections)"]
    S --> L["Add Lectures (POST /api/v1/admin/lectures)"]
    S --> Q["Add Quizzes (POST /api/v1/admin/quizzes)"]
    Q --> QN["Add Questions & Answers (POST /api/v1/admin/questions)"]
    L --> SUB["Submit (POST /api/v1/admin/courses/{id}/submit)"]
    QN --> SUB
    SUB --> R["Status: UNDER_REVIEW (content is locked)"]
    R --> A{"Admin Decision (PUT /api/v1/admin/courses/{id}/status)"}
    R -- "Owner cancels (POST .../unpublish)" --> UNPUB
    A -- "Approve" --> PUB["Status: PUBLISHED (visible and on sale)"]
    A -- "Refuse (+ reason)" --> UNPUB["Status: UNPUBLISHED (reason_refused stored)"]
    PUB -- "Admin takes down (+ reason) or owner stops selling" --> UNPUB
    UNPUB --> SUB
```

- **Submitting** needs an image, a description, a valid price and at least one lecture with a video.
- **Every content edit** starts in `CourseEdits`: it locks the `course` row, checks the access and the status, and sets `content_updated_at`. Status changes lock the same row, so they run one after the other.
- **Editing a course on sale** applies at once and keeps it `PUBLISHED`. Admins find these courses with `editedSinceReview=true` and recheck them.
- **Approving or rechecking** needs the `content_updated_at` that the admin loaded. If the course was edited since then, the request is refused.
- **Only `PUBLISHED` courses** can be found, added to the cart, ordered or joined for free. Enrolled students keep their access after a takedown, and an existing order can still be paid.
- **Deleting a section, lecture or quiz** sets `deleted_at`. The queries skip these rows, but students' progress, notes and discussion questions stay. A section must be empty first. Questions and answers are deleted for good.
- **A course on sale** keeps at least one lecture with a video.
- **A course that students have used** cannot be deleted. `learning` and `order` implement `ContentUseCheck` for this.
- **Slugs** are unique. Creating or renaming a course takes a PostgreSQL advisory lock, so that two requests cannot take the same title or slug.
- **Questions** have a type: `SINGLE_CHOICE` needs exactly 1 correct answer, `MULTIPLE_CHOICE` at least 2.

---

## 3. Cart → Order → Payment → Event-Driven Enrollment

Checkout uses **Spring Modulith's transactional outbox** (`event_publication`) to keep `payment` (L1), `order` (L4), and `learning` (L6) cleanly decoupled while ensuring reliable enrollment after payment confirmation. Students pay through VNPay or with a bank transfer through SePay. The full rules are in [spec 012](./specs/012-cart-order-payment-fixes.md).

### Paying through VNPay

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
    Order->>Order: apply promotions, then the coupon, and save Order (PENDING) with final prices
    Order->>Order: cancel unpaid orders with a same course or the same coupon
    Order->>Pay: create Payment (PENDING, expires in 15 minutes)
    Order-->>Student: ApiResponse(order_id)
    Note over Student,VNPay: A total of 0 needs no payment: the Payment is COMPLETED at once and the event is published

    Student->>Pay: POST /api/v1/payments/vn-pay (order_id, bank_code)
    Pay->>Pay: HMAC-SHA512 sign parameters with VNPayConfig
    Pay-->>Student: ApiResponse(payment_url)

    Student->>VNPay: Complete payment in browser/mobile
    VNPay-->>Student: Redirect with vnp_ResponseCode

    Student->>Pay: GET /api/v1/payments/vn-pay-callback (all vnp_* parameters)
    Pay->>Pay: Verify signature and amount, set Payment to COMPLETED
    Pay->>Outbox: Publish PaymentCompletedEvent(orderId, amount)
    Pay-->>Student: ApiResponse(VNPayResponse)

    Outbox-->>OL: @ApplicationModuleListener PaymentCompletedEvent
    OL->>OL: Update Order.status = SUCCESS and completed_at, and remove its courses from the cart
    OL->>Outbox: Publish OrderCompletedEvent(orderId, studentId, courseIds)

    Outbox-->>LL: @ApplicationModuleListener OrderCompletedEvent
    LL->>LL: Create LearningCourse enrollments (idempotent)
```

- **Prices:** for each course, the running promotion comes off first, then the coupon. Both are rounded down to a whole VND. `order_detail` stores the original and the final price, and totals, refunds and revenue use the final price.
- **Sales:** when an order succeeds, a course that the student already has is marked with `already_owned`. Its money is refunded, so it is not a sale and gives the instructor no earning.
- **Coupons:** a student can use a coupon once, and `max_uses` limits all students together. `PENDING` and `SUCCESS` orders count as uses.
- **Expiry:** `OrderExpiry` runs every minute. An order that was not paid within 15 minutes becomes `FAILURE` with the `failure_code` `EXPIRED`, its payment becomes `FAILED`, and its coupon use is released.
- **Late payments:** money that arrives for an expired, replaced or cancelled order still completes it, at the stored price.
- **VNPay's servers** confirm a payment through `GET /api/v1/payments/vn-pay-ipn`, in the same way as the callback. An unexpected failure answers `99`, so VNPay reports the result again.
- **Cart:** it holds a course at most once and does not change when an order is placed or fails. `GET /api/v1/carts` tells for each course whether it is `AVAILABLE`, `OWNED` or `NOT_ON_SALE`.
- **Ids:** orders and payments have UUIDs. A payment belongs to a student by id, so an email change does not matter.
- **Only payments make an order `SUCCESS`.** Admins can only cancel a `PENDING` order, with a reason.

### Payments whose result never arrived

`PaymentReconciliation` runs every minute. It asks VNPay's `querydr` API about each payment that got a link, is expired and has no result: right after the expiry, then every 10 minutes, up to 7 times. No database transaction is open during the call. A paid order becomes `SUCCESS`, even if it expired, was replaced or was cancelled.

### Paying with a bank transfer (SePay)

```mermaid
sequenceDiagram
    actor Student
    participant Pay as PaymentController (payment)
    participant Bank
    participant SePay
    participant Hook as SePayWebhookController (payment)
    participant Outbox as Outbox (event_publication)
    participant Tx as PaymentTransactionService (payment)

    Student->>Pay: POST /api/v1/payments/sepay (order_id)
    Pay-->>Student: ApiResponse(qr_url, amount, content with the payment code)
    Student->>Bank: Scan the QR code and transfer
    Bank-->>SePay: Money arrived
    SePay->>Hook: POST /api/v1/payments/sepay-webhook (Authorization: Apikey ...)
    Hook->>Tx: Save the transfer once, by SePay's id
    Tx->>Outbox: Publish BankTransferReceivedEvent
    Hook-->>SePay: {"success": true}
    Outbox-->>Tx: Find the payment by the code in the content
    alt One known code and the right amount
        Tx->>Outbox: Payment COMPLETED, publish PaymentCompletedEvent
    else Wrong amount
        Tx->>Tx: Put the payment on the review list
    else No code, several codes, or already paid
        Tx->>Tx: Leave the transfer to an admin
    end
    loop About every 3 seconds
        Student->>Student: GET /api/v1/orders/{orderId}/status
    end
```

- After `PaymentCompletedEvent`, everything is the same as with VNPay.
- The webhook answers with real HTTP status codes (401, 400, 500), because SePay only repeats a transfer when the status is not 2xx.
- An order can have a VNPay link and a QR code. The first money completes it. Later money is listed for the admins as `ALREADY_PAID`.

### What admins have to check

| List | Holds | Decision |
|---|---|---|
| `GET /api/v1/admin/payments/reviews` | Payments that the system cannot decide on: suspected fraud, reversed, wrong amount, or no answer from VNPay. The order is `FAILURE` with `UNDER_REVIEW` | `ACCEPT` completes the order, `CLOSE` leaves it failed |
| `GET /api/v1/admin/payments/transactions` | Money without a known order (`NO_CODE`), paid twice (`ALREADY_PAID`) or not handled within 15 minutes (`PROCESSING_FAILED`) | `ASSIGN` uses it for an order, `CLOSE` ends it |
| `GET /api/v1/admin/payments/refunds` | Money for courses that the student already owned | `PUT /api/v1/admin/payments/{paymentId}/refunded` |

The system never sends money back by itself. A failed step after a payment is retried every minute, up to 10 times (`PurchaseEventRetry`).

---

## 4. Student Learning Progress, Notes & Course Reviews

1. **My Learning**: `GET /api/v1/learning-course/student` returns enrolled courses with completion percentage computed from `LearningLecture` + `LearningQuiz` counts against total course curriculum items and any existing student `Review`.
2. **Track Video Lecture**: `POST /api/v1/learning-lectures` records `watching_second`, `finished`, and `access_time`.
3. **Track Quiz**: `POST /api/v1/learning-quizzes` marks a quiz `finished` and updates `access_time`.
4. **Timestamped Notes**: Students create, update, delete, and filter lecture notes by section (`/api/v1/notes/section/{sectionId}`) or course (`/api/v1/notes/course/{courseId}`).
5. **Course Reviews**: A student writes one review per course (`POST /api/v1/reviews`) and edits it later (`PUT /api/v1/reviews/{id}`). A second one returns `review_already_exists`, also for two requests at the same time (`uk_review_student_course`). Admins moderate via `PUT /api/v1/admin/reviews/{id}/status`. A refusal needs a reason, which the student sees until the review is approved. Editing an approved review sends it back for approval. Public search `GET /api/v1/reviews/search/{courseId}` returns only approved reviews, without the student's email, and the percentage per star. The ratings of a course count only approved reviews.

---

## 5. Lecture Q&A & Real-Time WebSocket Messaging

1. **REST Persistence**:
   - Enrolled students post questions on lectures (`POST /api/v1/question-lecture`). The three lists by lecture, section or course are paged, newest question first, each with all its answers, oldest first. `GET /api/v1/question-lecture/{id}` returns one question, for example from a notification.
   - Students reply via `/api/v1/student-answer`; instructors/admins reply via `/api/v1/user-answer`.
   - No response has the author's email. `id` and `role` together identify an author, because student and staff ids overlap.
   - Each student can post 10 questions and 30 answers an hour across all courses (`student-question` and `student-answer` under `rate-limit.rules`). Only valid requests with access count. Edits, deletions and staff answers are not limited.
   - A question with answers cannot be deleted. Deleting a question and answering it both lock its row, so one of them gets `question_already_answered` or `question_lecture_not_found`.
2. **Real-Time Broadcast (STOMP / SockJS)**:
   - Clients connect to `/ws` (plain WebSocket) or `/sockjs/ws` (SockJS fallback) with their token in the STOMP `CONNECT` command.
   - Clients subscribe to `/topic/questions/{questionId}`. [`StompSecurityInterceptor`](../src/main/java/com/backend/elearning/common/websocket/StompSecurityInterceptor.java) checks their access to the course and refuses every message that a client sends.
   - After a new answer is saved, [`AnswerBroadcaster`](../src/main/java/com/backend/elearning/discussion/internal/AnswerBroadcaster.java) sends it to `/topic/questions/{questionId}` without the author's email.
   - [`SocketConnections`](../src/main/java/com/backend/elearning/common/websocket/SocketConnections.java) closes the connections whose login session has ended.

```mermaid
sequenceDiagram
    actor Author
    actor Sub as Subscribers
    participant API as Answer API
    participant AB as AnswerBroadcaster
    participant Broker as STOMP Broker (/topic)

    Sub->>Broker: CONNECT with token, then SUBSCRIBE /topic/questions/{questionId}
    Author->>API: POST /api/v1/student-answer or /api/v1/user-answer
    API-->>Author: Saved answer
    API->>AB: AnswerCreatedEvent (after commit)
    AB->>Broker: convertAndSend("/topic/questions/{questionId}", AnswerLecture)
    Broker-->>Sub: New answer
```

---

### Notifications

| Type | When | Who |
|---|---|---|
| `PURCHASE_COMPLETED` | An order gives the student at least one new course | The student |
| `NEW_QUESTION` | A student asks a question | The course owner |
| `NEW_ANSWER` | Someone answers | The student who asked. When that student writes again, the course owner |
| `COURSE_REVIEWED` | An admin approves, refuses or takes down a course | The course owner |
| `PAYMENT_ACTION_REQUIRED` | A new item in one of the lists in "What admins have to check", except `PROCESSING_FAILED` | Every active admin |

```mermaid
sequenceDiagram
    participant M as Other module
    participant L as Listener of notification
    participant DB as notification table
    participant P as NotificationPusher
    participant E as NotificationMailer

    M->>L: Event (after commit)
    L->>DB: One row for each active recipient, unless it exists
    DB-->>P: NotificationSavedEvent for each new row
    P-->>P: /user/queue/notifications
    DB-->>E: NotificationSavedEvent for each new row
    E-->>E: Email to the current address
```

- Admins turn email and realtime on or off for each type with `PUT /api/v1/admin/settings/notifications`. With realtime off, the notification is not shown in the bell either. With both off, nothing is saved.
- The people who answer or review are not notified about it themselves.
- A row keeps the titles and content from the time it was created. `event_key` prevents a second notification when an event is handled again.
- A failed email or push is not repeated, and does not affect the other. Only `OrderCompletedEvent` is handled again after a failure.

---

## 6. Role-Scoped Analytics Dashboard & Excel Exports

`StatisticService` dynamically scopes queries based on the authenticated user's `ERole`:

| Endpoint | `ROLE_ADMIN` | `ROLE_INSTRUCTOR` |
|---|---|---|
| `GET /api/v1/statistic/dashboard` | Orders with a sale, approved reviews, courses, students with a verified email | The same for their own courses. Students are the different students of these courses |
| `GET /api/v1/statistic/time` | Revenue of all courses, per month of a year or per day of a month | Revenue of their own courses |
| `GET /api/v1/statistic/course` | Number of sales and revenue of every course in a period | The same for their own courses |
| `GET /api/v1/statistic/time/export` | The same numbers as `.xlsx` (`byte[]`, not wrapped in `ApiResponse`) | Same format |
| `GET /api/v1/statistic/course/export` | The same numbers as `.xlsx` (`byte[]`, not wrapped in `ApiResponse`) | Same format |

- **One definition of a sale:** a course in a `SUCCESS` order that the student did not have yet (`order_detail.already_owned = false`). Revenue is the sum of `final_price`. The dashboard, both reports and the best sellers use it, so their numbers match.
- **Time:** a sale belongs to the time the order succeeded (`orders.completed_at`, Vietnam time), not to the time it was placed or paid. The instructor's earning has the same time.

---

## 7. Media Upload & Binary File Download

All files are in one private S3 bucket behind CloudFront:

| Folder | Content | Who can open it |
|---|---|---|
| `media/` | Images and files | Everyone with the link |
| `videos/` | Lecture videos | Only with a signed link that is still valid |

### Images and files

- **Upload** (`POST /api/v1/medias`, or `POST /api/v1/medias/presigned-upload` to send the file straight to S3): both refuse videos and have the same limits. Students can upload images up to 5 MB, staff also files up to 100 MB.
- **Every upload gets a row in `media`** with its size. Images and files from before spec 019 have none, so they are not counted and never removed.
- **Get URL** (`GET /api/v1/medias/{id}`) and **delete** (`DELETE /api/v1/medias/{id}`, admins only).
- **Binary download** (`GET /api/v1/medias/download?fileUrl=...&fileName=...`): only accepts links to `media/{uuid}` and old Cloudinary links. It fetches file bytes via Spring `RestClient` and streams `application/octet-stream` directly as `ResponseEntity<byte[]>`.

### Lecture videos

```mermaid
sequenceDiagram
    participant I as Instructor
    participant A as API
    participant S as S3
    participant C as CloudFront
    participant W as Student

    I->>A: POST /admin/videos (name, type, size)
    A-->>I: id and upload link (10 minutes)
    I->>S: PUT the file
    I->>A: POST /admin/videos/{id}/complete
    A->>S: Is the file there?
    A-->>I: The video is ready
    I->>A: Save the lecture with the id
    W->>A: GET /lectures/{id}/video
    A->>A: Check access, sign the link
    A-->>W: Watch link (4 hours)
    W->>C: Play the video
```

- **Only the uploader and admins** can use a video. A lecture checks this when its `video` changes, not when it stays the same.
- **Access is checked for every watch link:** enrolled students, the course owner and admins, whatever the status of the course. Other APIs only return the id.
- **Locks:** the job and saving a lecture both lock the `media` row before they check it. So a video is never deleted while a lecture takes it. S3 is only called when no transaction is open. If S3 fails, the row keeps `deleted_at`, and the next run tries again.

### Storage limit

- **One limit for everything:** 50 GB for all videos, images and files, and 250 MB for a video. Admins change both. Instructors and admins see them and the storage in use (`/api/v1/admin/settings/media-storage`).
- **Space is taken before the upload** and is free again once the file is deleted. `StorageSpace` holds a lock while it adds up the sizes and saves the row, so uploads at the same time cannot exceed the limit.

### Removing unused media

- `UnusedMediaRemoval` runs every hour and deletes what nothing has used for 1 day, including unfinished uploads. Using it again starts the count again.
- **A video** is used by a lecture that is not deleted. **An image or file** is used when its id is in a photo, a course image or any text that people write. Hidden content counts, deleted sections, lectures and quizzes do not.
- `media` cannot call the modules above it, so it asks through `VideoUsage` and `MediaUsage`, which they implement. A new text field must be added there. `UnusedMediaRemovalTest` fails when it is forgotten.
- If one module cannot answer, nothing is deleted in that run.
