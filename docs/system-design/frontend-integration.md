# Frontend Integration Guide

API contract for client applications: path, access, validation, request and response of every endpoint.

**Contents**

1. [Conventions](#1-conventions)
2. [Shared response objects](#2-shared-response-objects)
3. [Authentication](#3-authentication)
4. [Users and students](#4-users-and-students)
5. [Categories](#5-categories)
6. [Courses](#6-courses)
7. [Course content: sections, lectures, quizzes, questions](#7-course-content)
8. [Cart](#8-cart)
9. [Coupons](#9-coupons)
10. [Promotions](#10-promotions)
11. [Orders](#11-orders)
12. [Payments](#12-payments)
13. [Learning progress](#13-learning-progress)
14. [Notes](#14-notes)
15. [Reviews](#15-reviews)
16. [Lecture Q&A](#16-lecture-qa)
17. [Realtime Q&A (WebSocket)](#17-realtime-qa-websocket)
18. [Statistics](#18-statistics)
19. [Media](#19-media)
20. [Error codes](#20-error-codes)
21. [Known issues](#21-known-issues)
22. [Notifications](#22-notifications)
23. [Account security: MFA and sessions](#23-account-security-mfa-and-sessions)
24. [Certificates](#24-certificates)
25. [Payouts](#25-payouts)
26. [Admin settings](#26-admin-settings)

---

## 1. Conventions

### Base URL and headers

- All paths start with `/api/v1`.
- JSON requests need `Content-Type: application/json`.
- Protected endpoints need `Authorization: Bearer <token>`. The token comes from login and lasts 15 days. There is no refresh token. It stops working earlier when its [session](#sessions) ends, for example after a logout or a password change.
- Do not send an expired token to public endpoints: any invalid token is rejected with `invalid_token`, even where no login is needed.

### Language

- Send `Accept-Language` with every request. The supported languages are `en` (default) and `vi`. The first supported one in the header counts, and `vi-VN` counts as `vi`.
- Only the `message` of errors depends on it. `status`, the error codes in `data`, enum values and the `message` `success` never change.
- Emails and [statistics](#18-statistics) use the `language` saved in the account instead. See [User](#user).

### Naming

- JSON body and response fields: `snake_case`.
- Query parameters: `camelCase`, exactly as written in this document (`pageNum`, `courseId`).

### Response envelope

**The HTTP status is always `200`, also for errors.** Read the `status` field in the body instead.

| `status` | Meaning | `data` |
|---|---|---|
| `"200"` | Success | The result |
| `"204"` | Success, nothing to return | `null` |
| `"400"` | Validation or business error | Error code (string) |
| `"401"` | Not logged in, invalid token, or the account was deactivated | `"unauthenticated"` or `"invalid_token"` |
| `"403"` | Role not allowed, or not enrolled in the course | `"unauthorized"` or `"course_not_enrolled"` |
| `"429"` | Too many requests | `"too_many_requests"` or `"account_locked"` |

Note that `status` is a string, not a number.

Success:

```json
{ "status": "200", "message": "success", "data": { "id": 1 } }
```

Success without content, called **No content** below:

```json
{ "status": "204", "message": "success", "data": null }
```

Error:

```json
{ "status": "400", "message": "Course 99 not found", "data": "course_not_found" }
```

Use `data` (the error code) for logic and `message` for display or logging. `message` is in the [language](#language) of the request. Only the first validation error is returned, and it does not name the field separately.

Unless noted otherwise, every JSON sample under **Response** is the complete body, including this envelope. The text next to **Response** names what `data` contains.

### Pagination

Paged endpoints accept:

| Query | Type | Default | Rule |
|---|---|---|---|
| `pageNum` | integer | `0` | Starts at 0. Negative values fail |
| `pageSize` | integer | `20` unless stated | At least 1 |

Most lists accept a `pageSize` of 1 to 50, and an invalid page returns `bad_request`. The lists of coupons, promotions, orders and `/admin/payments` have no upper limit, and an invalid page returns `internal_error` there.

They return this object in `data`, called **Page of X** below:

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

### Dates

Every point in time in a response is in UTC, in ISO 8601, and ends in `Z`: `2026-12-23T15:20:50Z`. It can have up to 6 decimals of a second. A time without a value is `null`. Convert it to the viewer's time zone before showing it.

| Value | Format | Example |
|---|---|---|
| Every time in a response, also in realtime messages | ISO 8601 in UTC | `2026-12-23T15:20:50Z` |
| Times that people enter: `start_time`, `end_time`, `from`, `to` | Local time without a time zone, `yyyy-MM-ddTHH:mm:ss`. The seconds can be left out | `2026-01-31T00:00:00` |
| `content_updated_at`, when an admin approves a course | Exactly the text that was received | `2026-12-26T10:15:30.123456Z` |
| `date_of_birth` | `yyyy-MM-dd`, or `""` | `1991-03-02` |
| `month` of a payout | `yyyy-MM` | `2027-01` |

**Times that people enter** are read in a time zone:

- **Coupons, promotions and the order list** take an optional `timezone`. Without it, the time zone of the account is used.
- **Statistics** always use the time zone of the account.
- A time zone is an IANA name such as `Asia/Ho_Chi_Minh` or `UTC`. Offsets such as `+07:00` are refused.
- An account has no time zone (`null`) until it is saved, and then counts as `UTC`. After a login, compare `user.timezone` with the browser's, and save it with the profile update if it is `null`.

A time that ends in `Z` or an offset, has fractions of a second, or uses the old format with a space returns `bad_request`. The response has the same moment in UTC: `2026-01-01T00:00:00` in `Asia/Ho_Chi_Minh` comes back as `2025-12-31T17:00:00Z`.

### Validation rules that apply everywhere

- **Required** below means the request fails or produces unusable data without the field.
- Numbers and booleans marked required must be present and not `null`. Otherwise the result is `bad_request`.
- An unknown enum value in a **body** returns `invalid_enum_value` with the allowed values. Enum values are case-sensitive.
- An unknown enum value in the **path or query** returns `invalid_enum_value` too. Any other badly typed value there returns `bad_request`, and a missing one returns `internal_error`.
- Rules marked **client-side** are not checked by the server. Enforce them in the UI.
- Text longer than these limits returns `bad_request`. In the registration and the student profile it returns `internal_error`:

| Field | Max length |
|---|---|
| `email` | 50 |
| `first_name`, `last_name` | 20 |
| Category name | 40 |
| Course title | 60 |
| Lecture title | 80 |
| Note content | 500 |
| Course description | Unlimited |
| `lecture_details` | 20,000 |
| Quiz description, question title, `answer_text`, answer `reason` | 2,000 |
| All other text | 255 |

### Enums

| Enum | Values |
|---|---|
| Role | `ROLE_ADMIN`, `ROLE_INSTRUCTOR`, `ROLE_STUDENT` |
| Gender | `MALE`, `FEMALE` |
| Question type | `SINGLE_CHOICE` (radio, exactly 1 correct answer), `MULTIPLE_CHOICE` (checkbox, at least 2) |
| Course level | `Beginner`, `Intermediate`, `Expert`, `AllLevel` |
| Course status, review status | `PUBLISHED`, `UNPUBLISHED`, `UNDER_REVIEW` |
| Order status | `PENDING`, `SUCCESS`, `FAILURE` |
| Failure code of an order | `PAYMENT_FAILED`, `EXPIRED`, `REPLACED`, `CANCELLED_BY_ADMIN`, `UNDER_REVIEW` |
| Availability of a cart item | `AVAILABLE`, `OWNED`, `NOT_ON_SALE` |
| Payment method | `VNPAY`, `SEPAY` |
| Curriculum type | `lecture`, `quiz` |
| Media type | `IMAGE`, `VIDEO`, `FILE` |
| Certificate status | `NOT_AVAILABLE`, `IN_PROGRESS`, `READY`, `ISSUED`, `REVOKED` |
| Language | `en`, `vi` |

### Rate limits

| Action | Limit |
|---|---|
| Login with a password | An email is locked for 15 minutes after 10 failures. Admins can [change this](#26-admin-settings) |
| Code of the login with MFA | 5 per account per 15 minutes. Reset by a successful login |
| Turning MFA on or off (shared) | 5 per account per 15 minutes. Reset by a success |
| Verify code | 5 per email per 15 minutes |
| Register, resend code, forgot password (shared) | 3 per email per 15 minutes |
| Student password change | 10 per 15 minutes. Reset by a success |
| Request a student email change | 3 per 15 minutes |
| Confirm a student email change | 5 per 15 minutes |
| Staff password, email and payout account change (shared) | 10 per 15 minutes. Reset by a success |
| Upload, presigned upload, video upload link (shared) | 60 per user per hour |
| New lecture question | 10 per student per hour, across all courses |
| New `student-answer` | 30 per student per hour, across all courses |
| All `/auth` endpoints | 100 per IP per minute |

They return `too_many_requests`, except the locked login, which returns `account_locked`. Both have `status` `"429"`, and the `message` states the seconds to wait.

### Access labels

| Label | Meaning |
|---|---|
| Public | No token needed |
| Any user | Any logged-in role |
| Student, Instructor, Admin | That role only |

---

## 2. Shared response objects

These objects appear inside `data`, alone, in a list or in a page. They are building blocks, **not complete responses**: the complete body is shown at each endpoint.

### User

```json
{
  "id": 2,
  "email": "instructor@example.com",
  "first_name": "In",
  "last_name": "Structor",
  "gender": "FEMALE",
  "active": true,
  "photo_url": "",
  "date_of_birth": "1991-03-02",
  "role": "ROLE_INSTRUCTOR",
  "timezone": "Asia/Ho_Chi_Minh",
  "language": "vi"
}
```

- `gender` and `date_of_birth` are `""` for students who have not set them.
- `timezone` is an IANA name, or `null` until it is saved. See [Dates](#dates).
- `language` is `en` or `vi`. A new account gets the language of the request that creates it, and staff created by an admin get `en`.
- Both are changed with the profile update: `PUT /students/profile` for students, `PUT /admin/users/{id}` for staff.

Instructors/admins and students are stored separately, so the same `id` can exist in both. Identify a person by `id` **and** `role`.

### UserSummary

```json
{
  "id": 1,
  "first_name": "An",
  "last_name": "Tran",
  "email": "student@example.com",
  "photo": "",
  "role": "ROLE_STUDENT"
}
```

### CourseCard

```json
{
  "id": 1,
  "title": "Spring Boot",
  "headline": "Build REST APIs",
  "level": "Beginner",
  "slug": "spring-boot",
  "total_duration_course": 125,
  "total_lectures": 2,
  "average_rating": 0.0,
  "rating_count": 0,
  "image": "https://example.com/image.png",
  "price": 200000,
  "discounted_price": 180000,
  "free": false,
  "created_by": "In Structor"
}
```

- `total_duration_course` is in seconds, `0` without videos.
- `total_lectures` counts lectures and quizzes.
- `headline` and `image` can be `null`.
- `price` is in VND.
- `average_rating` (1 decimal) and `rating_count` count only `PUBLISHED` reviews. Both are `0` for a course without any. Lists can be up to 5 minutes behind.
- `price` is the original price. `discounted_price` is the price after the running promotion, here 10%. Without a promotion both are equal. For a free course `discounted_price` is always `0`. Coupons change neither of them.
- Search, category and best-seller lists can show the old `discounted_price` for up to 5 minutes when a promotion starts or ends by itself. Course details, the cart and orders are always up to date.

### CourseBrief

```json
{
  "id": 1,
  "title": "Spring Boot",
  "headline": "Build REST APIs",
  "description": "Full description",
  "level": "Beginner",
  "image": "https://example.com/image.png"
}
```

### CourseDetail

```json
{
  "id": 1,
  "title": "Spring Boot",
  "headline": "Build REST APIs",
  "slug": "spring-boot",
  "objectives": ["Build an API"],
  "requirements": ["Basic Java"],
  "target_audiences": ["Backend developers"],
  "description": "Full description",
  "level": "Beginner",
  "image": "https://example.com/image.png",
  "created_at": "2026-12-23T15:20:51Z",
  "updated_at": "2026-12-23T15:20:52Z",
  "free": false,
  "price": 200000,
  "discounted_price": 200000,
  "status": "PUBLISHED",
  "category_id": 2,
  "rating_count": 0,
  "average_rating": 0.0,
  "total_lecture_course": 2,
  "total_duration_course": 125,
  "created_by": "In Structor",
  "sections": [],
  "user": {
    "id": 2,
    "full_name": "In Structor",
    "photo": "",
    "average_rating": 0.0,
    "number_of_review": 0,
    "number_of_student": 0,
    "number_of_course": 0,
    "courses": []
  },
  "learning": false,
  "breadcrumb": "Dev-Web",
  "reason": ""
}
```

- `sections` is a list of [Section](#section).
- `breadcrumb` is `parent category-category`. Without a parent, it starts with `-`, for example `-Web`.
- `reason` is why an admin refused the course or took it down. It has a value only in the `/admin/courses` APIs and is cleared on approval. Everywhere else it is `""`.
- The `/admin/courses` APIs also return two times, or `null` when there is none. The other APIs do not have these fields:
  - `content_updated_at`: the last change to the course or its content, for example `"2026-12-26T10:15:30.123456Z"`. Keep the exact text, because an admin sends it back to approve the course.
  - `reviewed_at`: the last approval or recheck by an admin.
- Fields that were never filled in are `null`, and `level` is `""`.
- **Reduced form:** only `GET /courses/{id}` and `GET /admin/courses/{id}` fill everything. Create, update and the admin list return `sections: []`, `user: null`, `discounted_price: 0`, `total_lecture_course: 0`, `total_duration_course: null` and a rating of `0`. `GET /courses/{slug}/learn` has the sections and `total_lecture_course`, but the same values for the other fields.

### Section

```json
{
  "id": 1,
  "title": "Introduction",
  "number": 1.0,
  "objective": "Understand the basics",
  "curriculums": []
}
```

`curriculums` mixes [Lecture](#lecture) and [Quiz](#quiz) items, sorted by `number`. Use `type` to tell them apart. A lecture and a quiz can have the same `id`.

### Lecture

```json
{
  "id": 1,
  "type": "lecture",
  "title": "What is Spring?",
  "number": 1.1,
  "video_id": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
  "lecture_details": "Lecture text",
  "duration": 125.0,
  "formatted_duration": "02:05",
  "finished": false,
  "watching_second": 0,
  "updated_at": "2026-12-23T15:20:52Z"
}
```

- `duration` is in seconds. `formatted_duration` is `mm:ss`, or `""` in create and update responses.
- `finished` and `watching_second` are the student's saved progress in `GET /courses/{slug}/learn`. Everywhere else they are `false` and `0`.

### Quiz

```json
{
  "id": 1,
  "type": "quiz",
  "title": "Check your knowledge",
  "number": 1.2,
  "description": "Short quiz",
  "finished": false,
  "questions": [],
  "updated_at": "2026-12-23T15:20:52Z"
}
```

`questions` is a list of [Question](#question). It is always empty in create and update responses.

For students, `GET /courses/{slug}/learn` also returns `best_score`, the highest score from 0 to 100, or `null` without an attempt. `finished` is `true` once the student has passed.

### Question

```json
{
  "id": 1,
  "title": "2 + 2 = ?",
  "type": "SINGLE_CHOICE",
  "answers": [
    { "id": 1, "answer_text": "4", "reason": "Basic math", "correct": true },
    { "id": 2, "answer_text": "5", "reason": "", "correct": false }
  ]
}
```

- `type` decides whether to show radio buttons or checkboxes. See [Enums](#enums).
- **Students** get `reason` and `correct` only after they have finished the quiz. Until then both fields are left out of the answers. The server [checks the answers](#post-apiv1learning-quizzesquizidattempts).
- Questions created before types existed may have no correct answer. They do not count in the score.
- The order of `answers` is not guaranteed.

---

## 3. Authentication

### Site

Each website signs in only one kind of account. Login, registration and social login need the header `X-Site-Origin` with the address the browser opened: scheme, host and, if it is not the default one, port. Capital letters do not matter.

| Site | Default address in development | Who can log in | Registration and social login |
|---|---|---|---|
| Student | `http://localhost:3000` | Students | Yes |
| Instructor | `http://instructor.localhost:3000` | Instructors | No |
| Admin | `http://admin.localhost:3000` | Admins | No |

A missing or unknown address returns `invalid_site`. The other endpoints, also `/auth/mfa/verify`, do not need the header.

### POST `/api/v1/auth/login`

**Access:** Public. Needs the [site](#site)

| Field | Type | Required | Validation |
|---|---|---|---|
| `email` | string | Yes | Email format |
| `password` | string | Yes | |

```json
{ "email": "student@example.com", "password": "secret123" }
```

**Response:** token and [User](#user)

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "user": {
      "id": 1,
      "email": "student@example.com",
      "first_name": "An",
      "last_name": "Tran",
      "gender": "",
      "active": true,
      "photo_url": "",
      "date_of_birth": "",
      "role": "ROLE_STUDENT",
      "timezone": "Asia/Ho_Chi_Minh",
      "language": "vi"
    },
    "mfa_required": false,
    "challenge_id": null
  }
}
```

**With MFA on,** the login is not finished yet. There is no token, and `challenge_id` is valid for 5 minutes. Ask for the code of the authenticator app and call [`POST /auth/mfa/verify`](#post-apiv1authmfaverify):

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "token": null,
    "user": null,
    "mfa_required": true,
    "challenge_id": "q3Jx...random...Zk8"
  }
}
```

So check `mfa_required` before you use `token`, also after a social login.

**Errors:** `invalid_site`, `auth_error` (also when the account belongs to another site), `account_locked` (too many failures, even if the password is right now), `account_not_verified` (offer "resend code"), `account_disabled`, `too_many_requests`

### POST `/api/v1/auth/mfa/verify`

Second step of a login with [MFA](#23-account-security-mfa-and-sessions). **Access:** Public

| Field | Type | Required | Validation |
|---|---|---|---|
| `challenge_id` | string | Yes | From the first step |
| `code` | string | Yes | 6 digits, sent as a string |

```json
{ "challenge_id": "q3Jx...random...Zk8", "code": "492039" }
```

**Response:** same as a login without MFA, with the token.

**Errors:** `bad_request`, `invalid_code` (wrong, or already used: wait for the next code), `mfa_challenge_expired` (start the login again), `auth_error` and `account_disabled` (the account changed since the first step), `too_many_requests`

### GET `/api/v1/auth/password-policy`

The requirements for new passwords. Load them for every form with a new password, because [admins can change them](#26-admin-settings). **Access:** Public

**Response:** the requirements

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "min_length": 8,
    "max_length": 64,
    "require_uppercase": false,
    "require_lowercase": false,
    "require_number": false,
    "require_special": false
  }
}
```

- A password also takes at most 72 bytes. Accented letters take 2 to 3 bytes.
- A special character is anything except a letter, a digit or a space.
- A password that does not fit returns `password_policy_violated`. The `message` lists everything that is missing.

### POST `/api/v1/auth/register`

Creates a student and emails a 6-digit code that lasts 15 minutes. **Access:** Public. Needs the [site](#site)

| Field | Type | Required | Validation |
|---|---|---|---|
| `first_name` | string | Yes | Not blank, max 20 |
| `last_name` | string | Yes | Not blank, max 20 |
| `email` | string | Yes | Email format, max 50, unique |
| `password` | string | Yes | Not blank, fits the [password policy](#get-apiv1authpassword-policy) |

```json
{
  "first_name": "An",
  "last_name": "Tran",
  "email": "student@example.com",
  "password": "secret123"
}
```

**Response:** same shape as login, with `token` = `null` and `user.active` = `false`. Verify the account, then log in.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "token": null,
    "user": {
      "id": 1,
      "email": "student@example.com",
      "first_name": "An",
      "last_name": "Tran",
      "gender": "",
      "active": false,
      "photo_url": "",
      "date_of_birth": "",
      "role": "ROLE_STUDENT",
      "timezone": null,
      "language": "vi"
    },
    "mfa_required": false,
    "challenge_id": null
  }
}
```

**Errors:** `bad_request`, `invalid_site`, `unauthorized` (on the instructor or admin site), `password_policy_violated`, `user_email_duplicated`, `account_not_verified` (already registered but not verified: a new code was sent), `too_many_requests`

### POST `/api/v1/auth/verify`

Used after registration and in the forgot-password flow. **Access:** Public

| Field | Type | Required | Validation |
|---|---|---|---|
| `email` | string | Yes | |
| `verification_code` | string | Yes | 6 digits, sent as a string |
| `type` | string | No | `"forgot"` for password reset. Anything else means registration |

```json
{ "email": "student@example.com", "verification_code": "123456", "type": "forgot" }
```

**Response:** string

Registration:

```json
{ "status": "200", "message": "success", "data": "Success" }
```

`type` = `"forgot"`: `data` is the reset token for `PUT /auth/password`. It lasts 15 minutes and works once.

```json
{
  "status": "200",
  "message": "success",
  "data": "WGRxNreoglS-lW-eyVpK_nDPuiqKWQC7o_Lr5Nti3LI"
}
```

**Errors:** `student_not_found`, `invalid_code` (wrong or expired), `account_disabled`, `too_many_requests`

### POST `/api/v1/auth/resend`

**Access:** Public. **Query:** `email` (required). No body.

**Response:** a confirmation text

```json
{ "status": "200", "message": "success", "data": "Verification code sent" }
```

**Errors:** `student_not_found`, `account_already_verified`, `account_disabled`, `too_many_requests`

### POST `/api/v1/auth/forgotpassword`

Emails a reset code. Works for students only. **Access:** Public. **Query:** `email` (required). No body.

**Response:** No content

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `student_not_found`, `account_disabled`, `too_many_requests`

### PUT `/api/v1/auth/password`

**Access:** Public

| Field | Type | Required | Validation |
|---|---|---|---|
| `email` | string | Yes | Not blank. **Send the reset token here, not the email address** |
| `password` | string | Yes | Not blank, fits the [password policy](#get-apiv1authpassword-policy) |

```json
{ "email": "WGRxNreoglS-lW-eyVpK_nDPuiqKWQC7o_Lr5Nti3LI", "password": "newsecret" }
```

**Response:** No content

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `bad_request`, `password_policy_violated` (the token can still be used), `invalid_code` (token wrong, used or expired)

The reset ends all sessions of the student and removes a login lock. MFA stays on.

**Password reset flow:** `forgotpassword` → user enters the code → `verify` with `type: "forgot"` → `password` with the returned token.

### GET `/api/v1/auth/social-login/{registrationId}`

Starts a Google or GitHub login. **Access:** Public. Needs the [site](#site). **Path:** `registrationId` = `google` or `github`.

**Response:** string, the provider URL to send the user to. Also sets the `oauth2_state` cookie (HttpOnly, Secure, 10 minutes).

```json
{
  "status": "200",
  "message": "success",
  "data": "https://accounts.google.com/o/oauth2/v2/auth?client_id=...&state=..."
}
```

**Errors:** `invalid_site`, `staff_password_login_required` (on the instructor or admin site), `invalid_provider`

### POST `/api/v1/auth/outbound`

Finishes a social login with the values the provider added to the redirect URL. **Access:** Public. Needs the [site](#site). The `oauth2_state` cookie must be sent.

| Field | Type | Required | Validation |
|---|---|---|---|
| `code` | string | Yes | Not blank |
| `state` | string | Yes | Not blank, must match the cookie |
| `registration_id` | string | Yes | Not blank, `google` or `github` |

```json
{ "code": "4/0AX4...", "state": "LRWoruoAhCBo0MSq...", "registration_id": "google" }
```

**Response:** same as login, also with MFA

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "user": {
      "id": 1,
      "email": "student@example.com",
      "first_name": "An",
      "last_name": "Tran",
      "gender": "",
      "active": true,
      "photo_url": "",
      "date_of_birth": "",
      "role": "ROLE_STUDENT",
      "timezone": "Asia/Ho_Chi_Minh",
      "language": "vi"
    },
    "mfa_required": false,
    "challenge_id": null
  }
}
```

**Errors:** `bad_request`, `invalid_site`, `invalid_oauth_state`, `invalid_provider`, `social_login_failed`, `oauth_email_not_verified`, `staff_password_login_required` (admins and instructors must use a password, and their sites have no social login), `account_not_verified`, `account_disabled`

The API does not allow cross-origin requests with credentials, so the cookie only works when the client and API share an origin, for example through a reverse proxy.

### POST `/api/v1/auth/outbound/authentication`

Older Google-only login without a state check. Prefer `/auth/outbound`. **Access:** Public. Needs the [site](#site). **Query:** `code` (required). No body.

**Response:** same as login.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "user": {
      "id": 1,
      "email": "student@example.com",
      "first_name": "An",
      "last_name": "Tran",
      "gender": "",
      "active": true,
      "photo_url": "",
      "date_of_birth": "",
      "role": "ROLE_STUDENT",
      "timezone": "Asia/Ho_Chi_Minh",
      "language": "vi"
    },
    "mfa_required": false,
    "challenge_id": null
  }
}
```

**Errors:** as `/auth/outbound`, except the state errors.

### POST `/api/v1/auth/logout`

Ends the current [session](#sessions). Send the token in the `Authorization` header.

**Response:** HTTP 200 with an **empty body**, not the usual envelope, also when the token is missing or no longer valid. The token stops working on the server. Delete it on the client too.

---

## 4. Users and students

"Users" are admins and instructors. Students have their own endpoints.

### GET `/api/v1/admin/users/paging`

**Access:** Admin. **Query:** `pageNum`, `pageSize`, `keyword` (optional, matches email)

**Response:** Page of users, last updated first. They have `mfa_enabled` instead of `timezone` and `language`

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 2,
        "email": "instructor@example.com",
        "first_name": "In",
        "last_name": "Structor",
        "gender": "FEMALE",
        "active": true,
        "photo_url": "",
        "date_of_birth": "1991-03-02",
        "role": "ROLE_INSTRUCTOR",
        "mfa_enabled": false
      }
    ]
  }
}
```

### GET `/api/v1/admin/users/{id}`

**Access:** Admin

**Response:** the user's details

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 2,
    "email": "instructor@example.com",
    "first_name": "In",
    "last_name": "Structor",
    "full_name": "In Structor",
    "headline": null,
    "gender": "FEMALE",
    "active": true,
    "photo": "",
    "date_of_birth": "1991-03-02",
    "role": "ROLE_INSTRUCTOR",
    "number_of_review": 0,
    "number_of_student": 0,
    "courses": [],
    "timezone": "Asia/Ho_Chi_Minh",
    "language": "vi"
  }
}
```

`headline` and `courses` are never filled here. Use `GET /users/{id}` for courses.

**Errors:** `user_not_found`

### GET `/api/v1/users/{id}`

Profile with courses. **Access:** Admin

**Response:** same shape as above, without `timezone` and `language`, and with `courses` as a list of [CourseCard](#coursecard) and `headline` as `""` when empty. The two counters are always 0.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 2,
    "email": "instructor@example.com",
    "first_name": "In",
    "last_name": "Structor",
    "full_name": "In Structor",
    "headline": "",
    "gender": "FEMALE",
    "active": true,
    "photo": "",
    "date_of_birth": "1991-03-02",
    "role": "ROLE_INSTRUCTOR",
    "number_of_review": 0,
    "number_of_student": 0,
    "courses": [
      {
        "id": 1,
        "title": "Spring Boot",
        "headline": "Build REST APIs",
        "level": "Beginner",
        "slug": "spring-boot",
        "total_duration_course": 125,
        "total_lectures": 2,
        "average_rating": 0.0,
        "rating_count": 0,
        "image": "https://example.com/image.png",
        "price": 200000,
        "discounted_price": 200000,
        "free": false,
        "created_by": "In Structor"
      }
    ]
  }
}
```

**Errors:** `user_not_found`

### POST `/api/v1/admin/users`

**Access:** Admin

| Field | Type | Required | Validation |
|---|---|---|---|
| `email` | string | Yes | Email format, max 50. Not used by another user or a student, ignoring case |
| `first_name` | string | Yes | Not blank, max 20 |
| `last_name` | string | Yes | Not blank, max 20 |
| `password` | string | Yes | Not blank, fits the [password policy](#get-apiv1authpassword-policy) |
| `gender` | enum | Yes | `MALE`, `FEMALE` |
| `active` | boolean | Yes | |
| `photo` | string | No | Image URL, max 255 |
| `day`, `month`, `year` | integer | Yes | Must form a real date, from 1900-01-01 until today (UTC) |
| `role` | enum | Yes | `ROLE_ADMIN` or `ROLE_INSTRUCTOR`. It cannot be changed later. Students register themselves |

```json
{
  "email": "instructor@example.com",
  "first_name": "In",
  "last_name": "Structor",
  "password": "secret123",
  "gender": "FEMALE",
  "active": true,
  "photo": "",
  "day": 2,
  "month": 3,
  "year": 1991,
  "role": "ROLE_INSTRUCTOR"
}
```

**Response:** [User](#user)

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 2,
    "email": "instructor@example.com",
    "first_name": "In",
    "last_name": "Structor",
    "gender": "FEMALE",
    "active": true,
    "photo_url": "",
    "date_of_birth": "1991-03-02",
    "role": "ROLE_INSTRUCTOR",
    "timezone": null,
    "language": "en"
  }
}
```

**Errors:** `bad_request`, `invalid_enum_value`, `password_policy_violated`, `user_email_duplicated`

### PUT `/api/v1/admin/users/{id}`

**Access:** Admin for anyone, Instructor for their own account only

| Field | Type | Required | Validation |
|---|---|---|---|
| `email` | string | No | Omit to keep. Otherwise as in create |
| `first_name`, `last_name` | string | Yes | Not blank, max 20 |
| `password` | string | No | Only for an admin who changes **another** user. Omit or send `""` to keep. Fits the [password policy](#get-apiv1authpassword-policy) |
| `gender` | enum | Yes | `MALE`, `FEMALE` |
| `active` | boolean | Yes | Ignored when the caller is an instructor |
| `photo` | string | No | Max 255. Omit or send `""` to keep |
| `day`, `month`, `year` | integer | Yes | As in create |
| `timezone` | string | No | [Time zone](#dates). Omit to keep |
| `language` | string | No | `en` or `vi`. Omit to keep |

```json
{
  "first_name": "In",
  "last_name": "Structor",
  "gender": "FEMALE",
  "active": true,
  "day": 2,
  "month": 3,
  "year": 1991,
  "timezone": "Asia/Ho_Chi_Minh",
  "language": "vi"
}
```

- **Own account:** nobody can change their own email or password here, which returns `bad_request`. Use the two endpoints below, which ask for the current password. An unchanged `email` is fine.
- **Role:** it cannot be changed. A `role` in the request is ignored.
- **Sessions:** a new email, a new password or `active: false` logs the user out everywhere.

**Response:** [User](#user)

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 2,
    "email": "instructor@example.com",
    "first_name": "In",
    "last_name": "Structor",
    "gender": "FEMALE",
    "active": true,
    "photo_url": "",
    "date_of_birth": "1991-03-02",
    "role": "ROLE_INSTRUCTOR",
    "timezone": "Asia/Ho_Chi_Minh",
    "language": "vi"
  }
}
```

**Errors:** `bad_request`, `invalid_enum_value`, `password_policy_violated`, `user_email_duplicated`, `user_not_found`, `unauthorized`, `own_account_not_allowed` (admins cannot deactivate themselves)

### PUT `/api/v1/admin/users/password`

Changes your own password. **Access:** Admin, Instructor

| Field | Type | Required | Validation |
|---|---|---|---|
| `current_password` | string | Yes | Not blank |
| `new_password` | string | Yes | Not blank, fits the [password policy](#get-apiv1authpassword-policy) |

```json
{ "current_password": "secret123", "new_password": "newsecret" }
```

**Response:** No content. This device stays logged in, and all others are logged out.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `bad_request`, `password_policy_violated`, `current_password_incorrect`, `too_many_requests`

### PUT `/api/v1/admin/users/email`

Changes your own email. **Access:** Admin, Instructor

| Field | Type | Required | Validation |
|---|---|---|---|
| `current_password` | string | Yes | Not blank |
| `new_email` | string | Yes | Email format, max 50. Not used by another user or a student, ignoring case |

```json
{ "current_password": "secret123", "new_email": "new@example.com" }
```

**Response:** No content. You are logged out everywhere, also on this device, so go to login.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `bad_request` (also when the email is the current one), `current_password_incorrect`, `user_email_duplicated`, `too_many_requests`

### DELETE `/api/v1/admin/users/{id}`

**Access:** Admin.

**Response:** No content

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `user_not_found`, `own_account_not_allowed`, `user_in_use` (the user has courses, answers, earnings or payouts: deactivate the account instead)

### PUT `/api/v1/admin/users/{id}/status/{status}`

**Access:** Admin. **Path:** `status` = `true` or `false`. No body.

**Response:** No content. Deactivating logs the user out everywhere

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `user_not_found`, `own_account_not_allowed` (admins cannot deactivate themselves)

### GET `/api/v1/admin/students/paging`

**Access:** Admin. **Query:** `pageNum`, `pageSize`, `keyword` (optional)

**Response:** Page of students, newest first

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 1,
        "email": "student@example.com",
        "first_name": "An",
        "last_name": "Tran",
        "gender": "",
        "active": true,
        "photo": "",
        "date_of_birth": "",
        "mfa_enabled": false
      }
    ]
  }
}
```

### PUT `/api/v1/admin/students/{id}/status/{status}`

**Access:** Admin. **Path:** `status` = `true` or `false`. No body.

**Response:** No content. Deactivating logs the student out everywhere

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `student_not_found`

### DELETE `/api/v1/admin/students/{id}/login-lock`

### DELETE `/api/v1/admin/users/{id}/login-lock`

Unlocks the login of a student or a staff user after too many failed logins. **Access:** Admin

**Response:** No content, also when the login is not locked

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `student_not_found` or `user_not_found`

### DELETE `/api/v1/admin/students/{id}/mfa`

### DELETE `/api/v1/admin/users/{id}/mfa`

Removes the [MFA](#23-account-security-mfa-and-sessions) of someone who lost their phone, and logs them out everywhere. **Access:** Admin

**Response:** No content

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `student_not_found` or `user_not_found`, `mfa_not_enabled`, `bad_request` (the own account: use `POST /mfa/totp/disable`)

### PUT `/api/v1/students/profile`

**Access:** Student, own profile only

| Field | Type | Required | Validation |
|---|---|---|---|
| `id` | integer | Yes | Id of the logged-in student |
| `first_name`, `last_name` | string | No | Omit to keep. Not blank (client-side), max 20 |
| `gender` | string | No | `MALE` or `FEMALE`. Omit to keep, do not send `""` |
| `photo` | string | No | Omit or `""` to keep |
| `day`, `month`, `year` | integer | No | Send all three or none. Must form a valid date |
| `timezone` | string | No | [Time zone](#dates). Omit to keep |
| `language` | string | No | `en` or `vi`. Omit to keep |

```json
{
  "id": 1,
  "first_name": "An",
  "last_name": "Tran",
  "gender": "MALE",
  "day": 1,
  "month": 2,
  "year": 2000,
  "timezone": "Asia/Ho_Chi_Minh",
  "language": "vi"
}
```

**Do not send `email` or `password`,** not even unchanged: both return `bad_request`. They have their own endpoints below.

**Response:** [User](#user)

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "email": "student@example.com",
    "first_name": "An",
    "last_name": "Tran",
    "gender": "MALE",
    "active": true,
    "photo_url": "",
    "date_of_birth": "2000-02-01",
    "role": "ROLE_STUDENT",
    "timezone": "Asia/Ho_Chi_Minh",
    "language": "vi"
  }
}
```

**Errors:** `bad_request` (also an unknown `timezone` or `language`), `unauthorized` (the `id` is not the logged-in student). An invalid gender or date returns `internal_error`.

### PUT `/api/v1/students/password`

**Access:** Student

| Field | Type | Required | Validation |
|---|---|---|---|
| `current_password` | string | Yes | Not blank |
| `new_password` | string | Yes | Not blank, fits the [password policy](#get-apiv1authpassword-policy) |

```json
{ "current_password": "secret123", "new_password": "newsecret" }
```

**Response:** same shape as [login](#post-apiv1authlogin), with a **new token**. All old tokens stop working, also the one of this request, so replace it at once. No MFA code is needed.

**Errors:** `bad_request`, `password_policy_violated`, `current_password_incorrect`, `too_many_requests`

Students who only use Google or GitHub got a generated password by email. They can also set one with the forgot-password flow.

### POST `/api/v1/students/email/change-request`

First step of an email change. Sends one code to the current email and another one to the new email. **Access:** Student

| Field | Type | Required | Validation |
|---|---|---|---|
| `new_email` | string | Yes | Email format, max 50, unique |

```json
{ "new_email": "new@example.com" }
```

**Response:** No content. A new request replaces the old one.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `bad_request` (also when the email is the current one), `user_email_duplicated`, `too_many_requests`

### PUT `/api/v1/students/email`

Second step, within 15 minutes. **Access:** Student

| Field | Type | Required | Validation |
|---|---|---|---|
| `current_email_code` | string | Yes | Code sent to the current email |
| `new_email_code` | string | Yes | Code sent to the new email |

```json
{ "current_email_code": "123456", "new_email_code": "654321" }
```

**Response:** same shape as [login](#post-apiv1authlogin), with a **new token**. All old tokens stop working, also the one of this request.

**Errors:** `bad_request`, `invalid_code` (one of them is wrong, or both expired), `user_email_duplicated`, `too_many_requests`

---

## 5. Categories

**Category** (object inside `data`)

```json
{
  "id": 2,
  "name": "Web",
  "description": "Web development",
  "is_publish": true,
  "created_at": "2026-12-23T15:20:50Z",
  "updated_at": "2026-12-23T15:20:50Z",
  "parent_id": 1
}
```

- `parent_id` is `-1` for a top-level category.
- Categories have at most 2 levels.
- The public endpoints leave out hidden categories (`is_publish: false`) and the children of a hidden category. Courses in a hidden category can still be found and bought.

### GET `/api/v1/category/{id}`

**Access:** Public.

**Response:** Category.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 2,
    "name": "Web",
    "description": "Web development",
    "is_publish": true,
    "created_at": "2026-12-23T15:20:50Z",
    "updated_at": "2026-12-23T15:20:50Z",
    "parent_id": 1
  }
}
```

**Errors:** `category_not_found` (unknown or hidden)

### GET `/api/v1/category/name/{name}`

**Access:** Public. **Path:** `name` = exact name, URL-encoded

**Response:** the category with its children

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "name": "Dev",
    "parent_id": -1,
    "childrens": [{"id": 2, "name": "Web", "parent_id": 1, "childrens": []}]
  }
}
```

**Errors:** `category_not_found` (unknown or hidden)

### GET `/api/v1/category/parents`

Top-level categories with their children. **Access:** Public

**Response:** list of categories, each with its children

```json
{
  "status": "200",
  "message": "success",
  "data": [
    {
      "id": 1,
      "name": "Dev",
      "description": "Development",
      "is_publish": true,
      "childrens": [
        {
          "id": 2,
          "name": "Web",
          "description": "Web development",
          "is_publish": true,
          "created_at": "2026-12-23T15:20:50Z",
          "updated_at": "2026-12-23T15:20:50Z",
          "parent_id": 1
        }
      ]
    }
  ]
}
```

`childrens` is a list of Category.

### GET `/api/v1/admin/category/paging`

**Access:** Admin. **Query:** `pageNum`, `pageSize`, `keyword` (optional)

**Response:** Page of Category, last updated first, with hidden ones

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 2,
        "name": "Web",
        "description": "Web development",
        "is_publish": true,
        "created_at": "2026-12-23T15:20:50Z",
        "updated_at": "2026-12-23T15:20:50Z",
        "parent_id": 1
      }
    ]
  }
}
```

### GET `/api/v1/admin/category/{id}`

One category, also a hidden one. **Access:** Admin

**Response:** Category, as in `GET /category/{id}`

**Errors:** `category_not_found`

### POST `/api/v1/admin/category`

**Access:** Admin

| Field | Type | Required | Validation |
|---|---|---|---|
| `name` | string | Yes | Not blank, max 40, unique ignoring case. Spaces around it are removed |
| `description` | string | No | Max 255 |
| `is_publish` | boolean | Yes | |
| `parent_id` | integer | No | Existing top-level category. Omit for top level, do not send `-1` |

```json
{ "name": "Web", "description": "Web development", "is_publish": true, "parent_id": 1 }
```

**Response:** Category

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 2,
    "name": "Web",
    "description": "Web development",
    "is_publish": true,
    "created_at": "2026-12-23T15:20:50Z",
    "updated_at": "2026-12-23T15:20:50Z",
    "parent_id": 1
  }
}
```

**Errors:** `bad_request`, `category_name_duplicated`, `category_not_found` (parent), `category_too_deep` (the parent is not a top-level category)

### PUT `/api/v1/admin/category/{id}`

**Access:** Admin. **Request:** same as create. Omitting `parent_id` moves the category to the top level.

**Response:** No content

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `bad_request`, `category_not_found`, `category_name_duplicated`, `parent_category_not_found`, `category_too_deep` (the new parent is not a top-level category, or this category has children), `parent_category_cannot_be_itself` (the parent is the category itself or one of its descendants)

### DELETE `/api/v1/admin/category/{id}`

**Access:** Admin.

**Response:** No content

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `category_not_found`, `category_has_children`, `category_has_courses`

---

## 6. Courses

### GET `/api/v1/courses/search`

Main catalogue search, newest first. Only `PUBLISHED` courses. **Access:** Public

| Query | Type | Required | Notes |
|---|---|---|---|
| `pageNum` | integer | No | Default `0` |
| `pageSize` | integer | No | Default `10`, at most `50` |
| `keyword` | string | No | Part of the title, case-insensitive |
| `ratingStar` | number | No | Minimum `average_rating`, for example `4.5` |
| `free` | boolean | No | Repeatable: `free=true&free=false` |
| `categoryName` | string | No | Exact name. Also matches the parent category |
| `level` | enum | No | `Beginner`, `Intermediate`, `Expert` or `AllLevel`. Repeatable: `level=Beginner&level=Expert` |

An empty `level=` or `free=` applies no filter.

**Response:** Page of [CourseCard](#coursecard)

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 10,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 1,
        "title": "Spring Boot",
        "headline": "Build REST APIs",
        "level": "Beginner",
        "slug": "spring-boot",
        "total_duration_course": 125,
        "total_lectures": 2,
        "average_rating": 0.0,
        "rating_count": 0,
        "image": "https://example.com/image.png",
        "price": 200000,
        "discounted_price": 200000,
        "free": false,
        "created_by": "In Structor"
      }
    ]
  }
}
```

### GET `/api/v1/courses/category/{categoryName}`

**Access:** Public. **Path:** exact category name; also matches the parent category. **Query:** `pageNum`, `pageSize`

**Response:** list of [CourseCard](#coursecard), without page information. Only `PUBLISHED` courses. An unknown category returns `[]`.

```json
{
  "status": "200",
  "message": "success",
  "data": [
    {
      "id": 1,
      "title": "Spring Boot",
      "headline": "Build REST APIs",
      "level": "Beginner",
      "slug": "spring-boot",
      "total_duration_course": 125,
      "total_lectures": 2,
      "average_rating": 0.0,
      "rating_count": 0,
      "image": "https://example.com/image.png",
      "price": 200000,
      "discounted_price": 200000,
      "free": false,
      "created_by": "In Structor"
    }
  ]
}
```

### GET `/api/v1/courses/suggestions`

**Access:** Public. **Query:** `keyword` (required)

**Response:** up to 6 course titles

```json
{ "status": "200", "message": "success", "data": ["Spring Boot", "Spring Security"] }
```

### GET `/api/v1/courses/{id}`

**Access:** Public

Only `PUBLISHED` courses, for every caller. Staff use `GET /admin/courses/{id}` for the others.

**Response:** [CourseDetail](#coursedetail) with an outline of the sections: no videos, lecture texts or questions.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "Spring Boot",
    "headline": "Build REST APIs",
    "slug": "spring-boot",
    "objectives": ["Build an API"],
    "requirements": ["Basic Java"],
    "target_audiences": ["Backend developers"],
    "description": "Full description",
    "level": "Beginner",
    "image": "https://example.com/image.png",
    "created_at": "2026-12-23T15:20:51Z",
    "updated_at": "2026-12-23T15:20:52Z",
    "free": false,
    "price": 200000,
    "discounted_price": 200000,
    "status": "PUBLISHED",
    "category_id": 2,
    "rating_count": 0,
    "average_rating": 0.0,
    "total_lecture_course": 2,
    "total_duration_course": 125,
    "created_by": "In Structor",
    "sections": [
      {
        "id": 1,
        "title": "Introduction",
        "number": 1.0,
        "objective": "Understand the basics",
        "curriculums": [
          {
            "id": 1,
            "type": "lecture",
            "title": "What is Spring?",
            "number": 1.1,
            "duration": 125.0,
            "formatted_duration": "02:05",
            "updated_at": "2026-12-23T15:20:52Z"
          },
          {
            "id": 1,
            "type": "quiz",
            "title": "Check your knowledge",
            "number": 1.2,
            "description": "Short quiz",
            "updated_at": "2026-12-23T15:20:52Z"
          }
        ]
      }
    ],
    "user": {
      "id": 2,
      "full_name": "In Structor",
      "photo": "",
      "average_rating": 0.0,
      "number_of_review": 0,
      "number_of_student": 0,
      "number_of_course": 0,
      "courses": []
    },
    "learning": false,
    "breadcrumb": "Dev-Web",
    "reason": ""
  }
}
```

**Errors:** `course_not_found` (unknown id, or not `PUBLISHED`)

`learning` is always `false`. To know whether a student is enrolled, use `GET /learning-course/student`.

### GET `/api/v1/courses/{slug}/learn`

Data for the learning screen. **Access:** Student (enrolled in the course), Instructor (own course), Admin. **Path:** `slug` exactly as returned by the API. It is case-sensitive, and older courses can have capital letters and accents in their slug.

**Response:** the course and the item to open first

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "course": {
      "id": 1,
      "title": "Spring Boot",
      "headline": "Build REST APIs",
      "slug": "spring-boot",
      "objectives": ["Build an API"],
      "requirements": ["Basic Java"],
      "target_audiences": ["Backend developers"],
      "description": "Full description",
      "level": "Beginner",
      "image": "https://example.com/image.png",
      "created_at": "2026-12-23T15:20:51Z",
      "updated_at": "2026-12-23T15:20:52Z",
      "free": false,
      "price": 200000,
      "discounted_price": 200000,
      "status": "PUBLISHED",
      "category_id": 2,
      "rating_count": 0,
      "average_rating": 0.0,
      "total_lecture_course": 2,
      "total_duration_course": null,
      "created_by": "In Structor",
      "sections": [
        {
          "id": 1,
          "title": "Introduction",
          "number": 1.0,
          "objective": "Understand the basics",
          "curriculums": [
            {
              "id": 1,
              "type": "lecture",
              "title": "What is Spring?",
              "number": 1.1,
              "video_id": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
              "lecture_details": "Lecture text",
              "duration": 125.0,
              "formatted_duration": "02:05",
              "finished": false,
              "watching_second": 60,
              "updated_at": "2026-12-23T15:20:52Z"
            },
            {
              "id": 1,
              "type": "quiz",
              "title": "Check your knowledge",
              "number": 1.2,
              "description": "Short quiz",
              "finished": true,
              "best_score": 100,
              "questions": [
                {
                  "id": 1,
                  "title": "2 + 2 = ?",
                  "type": "SINGLE_CHOICE",
                  "answers": [
                    {
                      "id": 1,
                      "answer_text": "4",
                      "reason": "Basic math",
                      "correct": true
                    },
                    { "id": 2, "answer_text": "5", "reason": "", "correct": false }
                  ]
                }
              ],
              "updated_at": "2026-12-23T15:20:52Z"
            }
          ]
        }
      ],
      "user": null,
      "learning": true,
      "breadcrumb": "Dev-Web",
      "reason": ""
    },
    "section_id": 1,
    "curriculum_id": 1,
    "second_watched": 60,
    "type": "lecture"
  }
}
```

- `course` is a [CourseDetail](#coursedetail) with sections, `learning: true` and `user: null`.
- **Item to open first:** `section_id`, `curriculum_id` and `type` point to the item the student used last, or to the first item when nothing was used yet. `second_watched` is the saved position in a lecture, and `0` for a quiz.
- **Course without items:** `section_id`, `curriculum_id` and `type` are `null`.
- **Quizzes:** students get `best_score`, and see `reason` and `correct` only in quizzes they have finished. See [Quiz](#quiz).
- **Course owner and admins:** they get every answer, no progress and no `best_score`.
- Enrolled students can still open a course that was taken down.

**Errors:** `course_not_found`, `course_not_enrolled`, `unauthorized` (another owner's course)

### GET `/api/v1/admin/courses/paging`

**Access:** Admin (all courses), Instructor (own courses)

**Query:** `pageNum`, `pageSize`, `keyword` (optional, title), `status` (optional, course status), `editedSinceReview` (optional, default `false`)

`editedSinceReview=true` returns only `PUBLISHED` courses that were edited after the last approval or recheck.

The course whose own fields or status changed last comes first. Editing its sections, lectures, quizzes or questions does not move it.

**Response:** Page of [CourseDetail](#coursedetail) in reduced form

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 1,
        "title": "Spring Boot",
        "headline": "Build REST APIs",
        "slug": "spring-boot",
        "objectives": ["Build an API"],
        "requirements": ["Basic Java"],
        "target_audiences": ["Backend developers"],
        "description": "Full description",
        "level": "Beginner",
        "image": "https://example.com/image.png",
        "created_at": "2026-12-23T15:20:51Z",
        "updated_at": "2026-12-23T15:20:52Z",
        "free": false,
        "price": 200000,
        "discounted_price": 0,
        "status": "PUBLISHED",
        "category_id": 2,
        "rating_count": 0,
        "average_rating": 0.0,
        "total_lecture_course": 0,
        "total_duration_course": null,
        "created_by": "In Structor",
        "sections": [],
        "user": null,
        "learning": false,
        "breadcrumb": "Dev-Web",
        "reason": "",
        "content_updated_at": "2026-12-26T10:15:30.123456Z",
        "reviewed_at": null
      }
    ]
  }
}
```

### POST `/api/v1/admin/courses`

Creates a draft. **Access:** Admin, Instructor

| Field | Type | Required | Validation |
|---|---|---|---|
| `title` | string | Yes | Not blank, max 60, unique |
| `category_id` | integer | Yes | Category that is not [hidden](#5-categories) |
| `free` | boolean | Yes | |
| `price` | integer | When `free` is `false` | VND, at least 1. Not saved for a free course |
| `headline`, `objectives`, `requirements`, `target_audiences`, `description`, `image`, `level` | | No | Same as in the update. An empty `image` is saved as `null` |

```json
{ "title": "Spring Boot", "category_id": 2, "free": false, "price": 200000 }
```

The slug is made from the title: `a-z`, `0-9` and `-` only, without accents. If it is taken, `-2`, `-3` and so on is added.

**Response:** [CourseDetail](#coursedetail) in reduced form, with `status` = `UNPUBLISHED`

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "Spring Boot",
    "headline": null,
    "slug": "spring-boot",
    "objectives": null,
    "requirements": null,
    "target_audiences": null,
    "description": null,
    "level": "",
    "image": null,
    "created_at": "2026-12-23T15:20:51Z",
    "updated_at": "2026-12-23T15:20:52Z",
    "free": false,
    "price": 200000,
    "discounted_price": 0,
    "status": "UNPUBLISHED",
    "category_id": 2,
    "rating_count": 0,
    "average_rating": 0.0,
    "total_lecture_course": 0,
    "total_duration_course": null,
    "created_by": "In Structor",
    "sections": [],
    "user": null,
    "learning": false,
    "breadcrumb": "Dev-Web",
    "reason": "",
    "content_updated_at": "2026-12-26T10:15:30.123456Z",
    "reviewed_at": null
  }
}
```

**Errors:** `course_title_duplicated`, `category_not_found` (unknown or hidden), `invalid_enum_value`, `bad_request` (invalid `title` or `price`, or missing `category_id`)

### PUT `/api/v1/admin/courses/{id}`

**Access:** Admin, Instructor

| Field | Type | Required | Validation |
|---|---|---|---|
| `title` | string | Yes | Not blank, max 60, unique |
| `headline` | string | No | Max 255 |
| `objectives` | string[] | No | Each line max 255 |
| `requirements` | string[] | No | Each line max 255 |
| `target_audiences` | string[] | No | Each line max 255 |
| `description` | string | No | |
| `level` | enum | Yes | Course level. Omitting it keeps the current one |
| `free` | boolean | Yes | |
| `price` | integer | When `free` is `false` | VND, at least 1. Not saved for a free course |
| `image` | string | No | Image URL, max 255. Send `""` to keep the current one |
| `category_id` | integer | Yes | The current category, or another one that is not [hidden](#5-categories) |

```json
{
  "title": "Spring Boot",
  "headline": "Build REST APIs",
  "objectives": ["Build an API"],
  "requirements": ["Basic Java"],
  "target_audiences": ["Backend developers"],
  "description": "Full description",
  "level": "Beginner",
  "free": false,
  "price": 200000,
  "image": "https://example.com/image.png",
  "category_id": 2
}
```

This is a full update: optional fields that are omitted are cleared, including `image`. The slug does not change.

**Response:** [CourseDetail](#coursedetail) in reduced form. `status` does not change, so an edit of a course on sale is visible at once.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "Spring Boot",
    "headline": "Build REST APIs",
    "slug": "spring-boot",
    "objectives": ["Build an API"],
    "requirements": ["Basic Java"],
    "target_audiences": ["Backend developers"],
    "description": "Full description",
    "level": "Beginner",
    "image": "https://example.com/image.png",
    "created_at": "2026-12-23T15:20:51Z",
    "updated_at": "2026-12-23T15:20:52Z",
    "free": false,
    "price": 200000,
    "discounted_price": 0,
    "status": "PUBLISHED",
    "category_id": 2,
    "rating_count": 0,
    "average_rating": 0.0,
    "total_lecture_course": 0,
    "total_duration_course": null,
    "created_by": "In Structor",
    "sections": [],
    "user": null,
    "learning": false,
    "breadcrumb": "Dev-Web",
    "reason": "",
    "content_updated_at": "2026-12-26T10:15:30.123456Z",
    "reviewed_at": null
  }
}
```

**Errors:** `course_not_found`, `category_not_found` (unknown or hidden), `course_title_duplicated`, `course_under_review`, `invalid_enum_value`, `bad_request` (invalid `title` or `price`, or missing `category_id`)

### GET `/api/v1/admin/courses/{id}`

The course for the editor and for the review, in any status. **Access:** Admin, Instructor (own courses)

**Response:** full [CourseDetail](#coursedetail) with videos, questions, `reason`, `content_updated_at` and `reviewed_at`.

**Errors:** `course_not_found`, `unauthorized`

### Course status

| From | Action | Who | Request | To |
|---|---|---|---|---|
| `UNPUBLISHED` | Submit | Owner, admins | `POST .../submit` | `UNDER_REVIEW` |
| `UNDER_REVIEW` | Cancel the submission | Owner | `POST .../unpublish` | `UNPUBLISHED` |
| `UNDER_REVIEW` | Approve | Admins | `PUT .../status` with `PUBLISHED` | `PUBLISHED` |
| `UNDER_REVIEW` | Refuse | Admins | `PUT .../status` with `UNPUBLISHED` and `reason` | `UNPUBLISHED` |
| `PUBLISHED` | Recheck after an edit | Admins | `PUT .../status` with `PUBLISHED` | `PUBLISHED` |
| `PUBLISHED` | Take down | Admins | `PUT .../status` with `UNPUBLISHED` and `reason` | `UNPUBLISHED` |
| `PUBLISHED` | Stop selling | Owner | `POST .../unpublish` | `UNPUBLISHED` |

- Any other step returns `invalid_course_status`.
- Nobody can edit a course or its content while it is `UNDER_REVIEW`. These requests return `course_under_review`.
- A course that is not `PUBLISHED` cannot be found or bought. Enrolled students keep their access.

### POST `/api/v1/admin/courses/{id}/submit`

Sends the course to the admins. No body. **Access:** Admin, Instructor (own courses)

The course needs an image, a description, a valid price and at least one lecture with a video.

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `course_not_found`, `unauthorized`, `invalid_course_status`, `course_not_ready`. The `message` of `course_not_ready` lists what is missing, for example `Course 12 is missing: image, lecture video`.

### POST `/api/v1/admin/courses/{id}/unpublish`

Cancels the submission, or stops selling the course. No body. **Access:** the owner of the course

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `course_not_found`, `unauthorized` (also for admins, who use `/status`), `invalid_course_status`

### PUT `/api/v1/admin/courses/{id}/status`

**Access:** Admin

| Field | Type | Required | Validation |
|---|---|---|---|
| `status` | enum | Yes | `PUBLISHED` or `UNPUBLISHED` |
| `reason` | string | When `status` is `UNPUBLISHED` | Not blank, max 255 |
| `content_updated_at` | string | When `status` is `PUBLISHED` | Exactly as returned when the admin loaded the course. Omit it when it was `null`. See [Dates](#dates) |

```json
{ "status": "PUBLISHED", "content_updated_at": "2026-12-26T10:15:30.123456Z" }
```

```json
{ "status": "UNPUBLISHED", "reason": "The video of lecture 3 has no sound" }
```

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `course_not_found`, `invalid_course_status`, `invalid_enum_value`, `bad_request` (missing `status` or invalid `reason`), `course_content_changed` (the course was edited after the admin loaded it: load it again and decide again)

### DELETE `/api/v1/admin/courses/{id}`

**Access:** Admin, Instructor.

**Response:** No content

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `course_not_found`, `course_under_review`, `course_has_sections`, `course_has_students`, `course_already_purchased` (in an order, paid or not), `course_has_carts`. A course in a promotion returns `course_in_promotion`: remove it from the promotion first.

### GET `/api/v1/admin/courses/promotions/{promotionId}`

The courses of this promotion, and those that can be added to it. **Access:** Admin

**Response:** list of courses

```json
{
  "status": "200",
  "message": "success",
  "data": [
    {"id": 1, "title": "Spring Boot", "assigned": true},
    {"id": 2, "title": "Java Basics", "assigned": false}
  ]
}
```

- `assigned` is `true` for a course in this promotion.
- `assigned` is `false` for a course that can be added. Courses in another promotion that overlaps this one in time are left out.

**Errors:** `promotion_not_found`

---

## 7. Course content

**Access** for every endpoint in this section: Admin, Instructor

`number` is the sort position and may be a decimal. Within a section, lectures and quizzes share one sequence.

Deleted lectures, quizzes and sections disappear from every screen, and using their id returns the not-found error. Students' progress, notes and discussion questions stay in the database. Notes of a deleted lecture are still returned, with a `lecture_id` that is no longer in the outline.

A course on sale keeps at least one lecture with a video. Deleting the last one or clearing its `video` returns `course_not_ready`, so the owner stops selling the course first.

Every create, update and delete in this section returns `course_under_review` while the course is `UNDER_REVIEW`. The owner cancels the submission first.

### Sections

#### POST `/api/v1/admin/sections`

| Field | Type | Required | Validation |
|---|---|---|---|
| `title` | string | Yes | Not blank, max 255 |
| `number` | number | Yes | |
| `objective` | string | No | Max 255 |
| `course_id` | integer | Yes | Existing course |

```json
{ "title": "Introduction", "number": 1, "objective": "Understand the basics", "course_id": 1 }
```

**Response:** [Section](#section) with `curriculums: []`.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "Introduction",
    "number": 1.0,
    "objective": "Understand the basics",
    "curriculums": []
  }
}
```

**Errors:** `course_not_found`

#### GET `/api/v1/admin/sections/{id}`

**Response:** [Section](#section) with all lectures and quizzes.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "Introduction",
    "number": 1.0,
    "objective": "Understand the basics",
    "curriculums": [
      {
        "id": 1,
        "type": "lecture",
        "title": "What is Spring?",
        "number": 1.1,
        "video_id": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
        "lecture_details": "Lecture text",
        "duration": 125.0,
        "formatted_duration": "02:05",
        "finished": false,
        "watching_second": 0,
        "updated_at": "2026-12-23T15:20:52Z"
      },
      {
        "id": 1,
        "type": "quiz",
        "title": "Check your knowledge",
        "number": 1.2,
        "description": "Short quiz",
        "finished": false,
        "questions": [
          {
            "id": 1,
            "title": "2 + 2 = ?",
            "type": "SINGLE_CHOICE",
            "answers": [
              { "id": 1, "answer_text": "4", "reason": "Basic math", "correct": true },
              { "id": 2, "answer_text": "5", "reason": "", "correct": false }
            ]
          }
        ],
        "updated_at": "2026-12-23T15:20:52Z"
      }
    ]
  }
}
```

**Errors:** `section_not_found`

#### PUT `/api/v1/admin/sections/{id}`

**Request:** same as create. `course_id` must be the section's current course.

**Response:** [Section](#section). `curriculums` is always `[]` here, so do not overwrite the list you have.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "Introduction",
    "number": 1.0,
    "objective": "Understand the basics",
    "curriculums": []
  }
}
```

**Errors:** `section_not_found`, `bad_request` (wrong `course_id`)

#### DELETE `/api/v1/admin/sections/{id}`

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `section_not_found`, `section_has_items` (the section still has lectures or quizzes)

### Lectures

#### POST `/api/v1/admin/lectures`

| Field | Type | Required | Validation |
|---|---|---|---|
| `title` | string | Yes | Not blank, max 80 |
| `number` | number | Yes | |
| `video` | UUID | No | Id of a [video](#lecture-videos) that is ready and that you uploaded. Admins can use every video. Returned as `video_id` |
| `duration` | integer | Yes | Seconds, 0 or more. At least 1 with a video |
| `lecture_details` | string | No | Max 20,000 |
| `section_id` | integer | Yes | Existing section |

```json
{ "title": "What is Spring?", "number": 1.1, "duration": 0, "section_id": 1 }
```

The video and the text can also be added later with the update endpoint.

**Response:** [Lecture](#lecture).

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "type": "lecture",
    "title": "What is Spring?",
    "number": 1.1,
    "video_id": null,
    "lecture_details": null,
    "duration": 0.0,
    "formatted_duration": "",
    "finished": false,
    "watching_second": 0,
    "updated_at": "2026-12-23T15:20:52Z"
  }
}
```

**Errors:** `bad_request` (also for a `video` that is not an id), `section_not_found`, `video_not_found`, `video_not_uploaded`

#### PUT `/api/v1/admin/lectures/{id}`

| Field | Type | Required | Validation |
|---|---|---|---|
| `title` | string | Yes | Not blank, max 80 |
| `number` | number | Yes | |
| `video` | UUID | No | Id of a [video](#lecture-videos) that is ready and that you uploaded. Admins can use every video. Returned as `video_id` |
| `duration` | integer | Yes | Seconds, 0 or more. At least 1 with a video |
| `lecture_details` | string | No | Max 20,000 |
| `section_id` | integer | Yes | Must be the lecture's current section |

```json
{
  "title": "What is Spring?",
  "number": 1.1,
  "video": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
  "duration": 125,
  "lecture_details": "Lecture text",
  "section_id": 1
}
```

This is a full update: omitting `video` or `lecture_details` clears it. An unchanged `video` is not checked again, so you can edit a lecture whose video an admin added.

**Response:** [Lecture](#lecture).

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "type": "lecture",
    "title": "What is Spring?",
    "number": 1.1,
    "video_id": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
    "lecture_details": "Lecture text",
    "duration": 125.0,
    "formatted_duration": "",
    "finished": false,
    "watching_second": 0,
    "updated_at": "2026-12-23T15:20:52Z"
  }
}
```

**Errors:** `bad_request`, `lecture_not_found`, `lecture_section_mismatch`, `video_not_found`, `video_not_uploaded`, `course_not_ready` (it clears the last video of a course on sale)

#### DELETE `/api/v1/admin/lectures/{id}`

**Response:** No content, also when the id does not exist

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `course_not_ready` (it has the last video of a course on sale)

### Quizzes

#### POST `/api/v1/admin/quizzes`

| Field | Type | Required | Validation |
|---|---|---|---|
| `title` | string | Yes | Not blank, max 255 |
| `number` | number | Yes | |
| `description` | string | No | Max 2,000 |
| `section_id` | integer | Yes | Existing section |

```json
{ "title": "Check your knowledge", "number": 1.2, "description": "Short quiz", "section_id": 1 }
```

**Response:** [Quiz](#quiz).

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "type": "quiz",
    "title": "Check your knowledge",
    "number": 1.2,
    "description": "Short quiz",
    "finished": false,
    "questions": [],
    "updated_at": "2026-12-23T15:20:52Z"
  }
}
```

**Errors:** `section_not_found`

#### PUT `/api/v1/admin/quizzes/{id}`

**Request:** same as create. `section_id` must be the quiz's current section.

**Response:** [Quiz](#quiz). `questions` is always `[]` here, so do not overwrite the list you have.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "type": "quiz",
    "title": "Check your knowledge",
    "number": 1.2,
    "description": "Short quiz",
    "finished": false,
    "questions": [],
    "updated_at": "2026-12-23T15:20:52Z"
  }
}
```

**Errors:** `quiz_not_found`, `lecture_section_mismatch`

#### DELETE `/api/v1/admin/quizzes/{id}`

Deletes the quiz with its questions.

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `quiz_not_found`

### Questions

#### POST `/api/v1/admin/questions`

| Field | Type | Required | Validation |
|---|---|---|---|
| `title` | string | Yes | Not blank, max 2,000 |
| `type` | enum | Yes | `SINGLE_CHOICE` or `MULTIPLE_CHOICE` |
| `quiz_id` | integer | Yes | Existing quiz |
| `answers` | object[] | Yes | Must contain the correct answers |
| `answers[].answer_text` | string | Yes | Not blank, max 2,000 |
| `answers[].reason` | string | No | Explanation shown to the student, max 2,000 |
| `answers[].correct` | boolean | Yes | `SINGLE_CHOICE`: exactly one `true`. `MULTIPLE_CHOICE`: at least two |

```json
{
  "title": "2 + 2 = ?",
  "type": "SINGLE_CHOICE",
  "quiz_id": 1,
  "answers": [
    { "answer_text": "4", "reason": "Basic math", "correct": true },
    { "answer_text": "5", "reason": "", "correct": false }
  ]
}
```

**Response:** [Question](#question).

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "2 + 2 = ?",
    "type": "SINGLE_CHOICE",
    "answers": [
      { "id": 1, "answer_text": "4", "reason": "Basic math", "correct": true },
      { "id": 2, "answer_text": "5", "reason": "", "correct": false }
    ]
  }
}
```

**Errors:** `quiz_not_found`, `invalid_correct_answers`, `invalid_enum_value` (unknown `type`), `bad_request` (a field is missing, blank or too long)

#### GET `/api/v1/admin/questions/{id}`

**Response:** [Question](#question).

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "2 + 2 = ?",
    "type": "SINGLE_CHOICE",
    "answers": [
      { "id": 1, "answer_text": "4", "reason": "Basic math", "correct": true },
      { "id": 2, "answer_text": "5", "reason": "", "correct": false }
    ]
  }
}
```

**Errors:** `question_not_found`

#### PUT `/api/v1/admin/questions/{id}`

**Request:** same as create, plus `answers[].id`:

- With `id`: updates that answer.
- Without `id`: adds a new answer.
- Answers left out are kept, not deleted. To delete one, use the endpoint below. They also count as correct answers, so to choose another correct answer, send the old one with `correct: false` in the same request.
- `answers: []` keeps every answer.

**Response:** [Question](#question), containing only the answers that were sent

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "2 + 2 = ?",
    "type": "SINGLE_CHOICE",
    "answers": [
      { "id": 1, "answer_text": "4", "reason": "Basic math", "correct": true },
      { "id": 2, "answer_text": "5", "reason": "", "correct": false }
    ]
  }
}
```

**Errors:** `question_not_found`, `answer_not_found`, `invalid_correct_answers`, `invalid_enum_value`, `bad_request` (wrong `quiz_id`)

#### DELETE `/api/v1/admin/questions/{id}`

Deletes the question and its answers for good. A quiz can be left without questions.

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `question_not_found`

#### DELETE `/api/v1/admin/questions/{questionId}/answers/{answerId}`

Deletes one answer for good. The remaining answers must still fit the `type`, so to delete the only correct answer, mark another one as correct first.

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `question_not_found`, `answer_not_found` (also for an answer of another question), `invalid_correct_answers`

---

## 8. Cart

**Access** for every endpoint in this section: Student

**CartItem** (object inside `data`)

```json
{
  "id": 1,
  "course": {
    "id": 1,
    "title": "Spring Boot",
    "headline": "Build REST APIs",
    "level": "Beginner",
    "slug": "spring-boot",
    "total_duration_course": 125,
    "total_lectures": 2,
    "average_rating": 0.0,
    "rating_count": 0,
    "image": "https://example.com/image.png",
    "price": 200000,
    "discounted_price": 200000,
    "free": false,
    "created_by": "In Structor"
  },
  "buy_later": false,
  "availability": "AVAILABLE"
}
```

`course` is a [CourseCard](#coursecard).

| `availability` | Meaning |
|---|---|
| `AVAILABLE` | Can be bought |
| `OWNED` | The student already has this course |
| `NOT_ON_SALE` | The course is no longer on sale |

Send only `AVAILABLE` courses to `POST /orders`. The other items stay in the cart until the student removes them.

### GET `/api/v1/carts`

**Response:** list of CartItem, including the "buy later" ones

```json
{
  "status": "200",
  "message": "success",
  "data": [
    {
      "id": 1,
      "course": {
        "id": 1,
        "title": "Spring Boot",
        "headline": "Build REST APIs",
        "level": "Beginner",
        "slug": "spring-boot",
        "total_duration_course": 125,
        "total_lectures": 2,
        "average_rating": 0.0,
        "rating_count": 0,
        "image": "https://example.com/image.png",
        "price": 200000,
        "discounted_price": 200000,
        "free": false,
        "created_by": "In Structor"
      },
      "buy_later": false,
      "availability": "AVAILABLE"
    }
  ]
}
```

### POST `/api/v1/carts/add-to-cart/course/{courseId}`

No body.

**Response:** CartItem. Adding a course twice returns the existing item.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "course": {
      "id": 1,
      "title": "Spring Boot",
      "headline": "Build REST APIs",
      "level": "Beginner",
      "slug": "spring-boot",
      "total_duration_course": 125,
      "total_lectures": 2,
      "average_rating": 0.0,
      "rating_count": 0,
      "image": "https://example.com/image.png",
      "price": 200000,
      "discounted_price": 200000,
      "free": false,
      "created_by": "In Structor"
    },
    "buy_later": false,
    "availability": "AVAILABLE"
  }
}
```

**Errors:** `course_not_found` (unknown, or not on sale), `course_already_enrolled`

### PUT `/api/v1/carts/{cartId}`

Switches `buy_later` between `true` and `false`. No body.

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `cart_not_found`, `unauthorized` (another student's item)

### DELETE `/api/v1/carts/{cartId}`

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `cart_not_found`, `unauthorized` (another student's item)

---

## 9. Coupons

**Coupon** (object inside `data`)

```json
{
  "id": 1,
  "code": "SAVE20",
  "discount_percent": 20,
  "start_time": "2025-12-31T17:00:00Z",
  "end_time": "2027-12-31T16:59:59Z"
}
```

**AdminCoupon** has two more fields, which only the admin APIs return:

```json
{
  "id": 1,
  "code": "SAVE20",
  "discount_percent": 20,
  "start_time": "2025-12-31T17:00:00Z",
  "end_time": "2027-12-31T16:59:59Z",
  "max_uses": 100,
  "used_count": 12
}
```

- `code` ignores case and spaces around it. The server stores and returns it in upper case.
- A coupon works from `start_time` until just before `end_time`.
- `max_uses` is how many orders of all students together can use the coupon. `null` means no limit.
- `used_count` counts orders with status `SUCCESS` or `PENDING`. It can be higher than `max_uses`, after the limit was lowered or a late payment arrived.
- Each student can use a coupon once.

### GET `/api/v1/coupons/code/{code}`

Checks a coupon before ordering. **Access:** Public

**Response:** Coupon.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "code": "SAVE20",
    "discount_percent": 20,
    "start_time": "2025-12-31T17:00:00Z",
    "end_time": "2027-12-31T16:59:59Z"
  }
}
```

**Errors:** `coupon_not_found`, `coupon_expired` (expired or not started yet), `coupon_used_up` (no uses left)

This is only a preview. It does not know the student, so `POST /orders` can still refuse the coupon.

### GET `/api/v1/admin/coupons/paging`

**Access:** Admin. **Query:** `pageNum`, `pageSize`.

**Response:** Page of AdminCoupon, newest first

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 1,
        "code": "SAVE20",
        "discount_percent": 20,
        "start_time": "2025-12-31T17:00:00Z",
        "end_time": "2027-12-31T16:59:59Z",
        "max_uses": 100,
        "used_count": 12
      }
    ]
  }
}
```

### POST `/api/v1/admin/coupons`

**Access:** Admin

| Field | Type | Required | Validation |
|---|---|---|---|
| `code` | string | Yes | 1 to 50 unaccented letters, digits, `-` or `_`. Unique, ignoring case |
| `discount_percent` | integer | Yes | Whole number from 1 to 100 |
| `max_uses` | integer | No | At least 1. Omit it or send `null` for no limit |
| `start_time` | string | Yes | Local time, `yyyy-MM-ddTHH:mm:ss` |
| `end_time` | string | Yes | Local time, `yyyy-MM-ddTHH:mm:ss`, after `start_time` |
| `timezone` | string | No | Time zone of both times. Without it, that of the account. See [Dates](#dates) |

```json
{
  "code": "SAVE20",
  "discount_percent": 20,
  "max_uses": 100,
  "start_time": "2026-01-01T00:00:00",
  "end_time": "2027-12-31T23:59:59",
  "timezone": "Asia/Ho_Chi_Minh"
}
```

**Response:** AdminCoupon

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "code": "SAVE20",
    "discount_percent": 20,
    "start_time": "2025-12-31T17:00:00Z",
    "end_time": "2027-12-31T16:59:59Z",
    "max_uses": 100,
    "used_count": 0
  }
}
```

**Errors:** `bad_request`, `coupon_code_duplicated`, `coupon_invalid_date_range`

### PUT `/api/v1/admin/coupons/{couponId}`

**Access:** Admin. **Request:** same as create. `max_uses` can be set below `used_count`: then nobody else can use the coupon, and existing orders do not change.

**Response:** AdminCoupon

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "code": "SAVE20",
    "discount_percent": 20,
    "start_time": "2025-12-31T17:00:00Z",
    "end_time": "2027-12-31T16:59:59Z",
    "max_uses": 100,
    "used_count": 12
  }
}
```

**Errors:** `bad_request`, `coupon_not_found`, `coupon_code_duplicated`, `coupon_invalid_date_range`

The times in the response are in UTC. To fill in the form again, convert them to the time zone that you send with the update.

### DELETE `/api/v1/admin/coupons/{id}`

**Access:** Admin.

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `coupon_not_found`, `coupon_has_orders`. To stop a coupon that has orders, change its `end_time`.

---

## 10. Promotions

**Access** for every endpoint in this section: Admin

**Promotion** (object inside `data`)

```json
{
  "id": 1,
  "name": "New Year Sale",
  "discount_percent": 10,
  "start_time": "2025-12-31T17:00:00Z",
  "end_time": "2026-01-31T16:59:59Z"
}
```

- A promotion lowers the price of its courses from `start_time` until just before `end_time`. See `discounted_price` in [CourseCard](#coursecard).
- A course cannot be in two promotions that overlap in time. A promotion may start exactly when another one ends.
- After an admin changes a promotion or its courses, the prices in all lists are right at once.

### GET `/api/v1/admin/promotions/paging`

**Query:** `pageNum`, `pageSize`.

**Response:** Page of Promotion, newest first

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 1,
        "name": "New Year Sale",
        "discount_percent": 10,
        "start_time": "2025-12-31T17:00:00Z",
        "end_time": "2026-01-31T16:59:59Z"
      }
    ]
  }
}
```

### POST `/api/v1/admin/promotions`

| Field | Type | Required | Validation |
|---|---|---|---|
| `name` | string | Yes | Not blank, at most 255 characters |
| `discount_percent` | integer | Yes | Whole number from 1 to 100 |
| `start_time` | string | Yes | Local time, `yyyy-MM-ddTHH:mm:ss` |
| `end_time` | string | Yes | Local time, `yyyy-MM-ddTHH:mm:ss`, after `start_time` |
| `timezone` | string | No | Time zone of both times. Without it, that of the account. See [Dates](#dates) |

```json
{
  "name": "New Year Sale",
  "discount_percent": 10,
  "start_time": "2026-01-01T00:00:00",
  "end_time": "2026-01-31T23:59:59",
  "timezone": "Asia/Ho_Chi_Minh"
}
```

**Response:** Promotion.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "name": "New Year Sale",
    "discount_percent": 10,
    "start_time": "2025-12-31T17:00:00Z",
    "end_time": "2026-01-31T16:59:59Z"
  }
}
```

**Errors:** `bad_request`, `promotion_invalid_date_range`

### PUT `/api/v1/admin/promotions/{promotionId}`

**Request:** same as create.

**Response:** Promotion

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "name": "New Year Sale",
    "discount_percent": 10,
    "start_time": "2025-12-31T17:00:00Z",
    "end_time": "2026-01-31T16:59:59Z"
  }
}
```

**Errors:** `bad_request`, `promotion_not_found`, `promotion_invalid_date_range`, `promotion_conflict` (one of its courses is in another promotion that overlaps the new dates)

The times in the response are in UTC. To fill in the form again, convert them to the time zone that you send with the update.

### DELETE `/api/v1/admin/promotions/{promotionId}`

**Response:** No content

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `promotion_not_found`, `promotion_has_courses` (remove its courses first)

### POST `/api/v1/admin/add/course/{courseId}/to/promotion/{promotionId}`

No body.

**Response:** No content

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `promotion_not_found`, `course_not_found`, `promotion_conflict` (already in this promotion, or in one that overlaps in time)

### DELETE `/api/v1/admin/remove/course/{courseId}/from/promotion/{promotionId}`

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `promotion_not_found`, `course_not_found`

---

## 11. Orders

**Order** (object inside `data`)

```json
{
  "id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5",
  "student": "student@example.com",
  "coupon": "SAVE20",
  "created_at": "2026-12-23T15:21:37Z",
  "status": "PENDING",
  "failure_code": null,
  "order_details": [
    {
      "id": 1,
      "course": {
        "id": 1,
        "title": "Spring Boot",
        "headline": "Build REST APIs",
        "description": "Full description",
        "level": "Beginner",
        "image": "https://example.com/image.png"
      },
      "price": 200000,
      "final_price": 160000
    }
  ],
  "total_price": 160000
}
```

- `course` is a [CourseBrief](#coursebrief).
- `id` is a UUID string, like every order and payment id. A malformed id returns `bad_request`.
- `failure_code` is set only when `status` is `FAILURE`:

| `failure_code` | Meaning | Tell the student to |
|---|---|---|
| `PAYMENT_FAILED` | The payment failed or was cancelled | Order again |
| `EXPIRED` | Not paid within 15 minutes | Order again |
| `REPLACED` | Replaced by a newer order, or the course was bought with another order | Use the other order |
| `CANCELLED_BY_ADMIN` | An admin cancelled it | Contact an admin |
| `UNDER_REVIEW` | An admin is checking the payment | Wait, and **not pay again** |

- `coupon` is the text `"No coupon"` when none was used.
- `price` is the original price of the course. `final_price` is what the student pays for it, after the promotion and then the coupon.
- `total_price` is the sum of `final_price`. All these prices are saved with the order, so later changes to a coupon, promotion or course do not affect them.

### POST `/api/v1/orders`

**Access:** Student

| Field | Type | Required | Validation |
|---|---|---|---|
| `coupon_code` | string | No | Running coupon with uses left, that the student has not used yet. Ignores case. Omit it or send `null` when unused: `""` fails |
| `order_details` | object[] | Yes | At least one item |
| `order_details[].course_id` | integer | Yes | Course on sale |

```json
{ "coupon_code": "SAVE20", "order_details": [{ "course_id": 1 }] }
```

**Prices:** the server calculates them for each course and rounds every discount down to a whole VND. To show the same total before ordering:

```
final_price = discounted_price - floor(discounted_price * coupon_percent / 100)
```

**Response:** the new order id

```json
{ "status": "200", "message": "success", "data": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5" }
```

**Errors:** `bad_request`, `coupon_not_found`, `coupon_expired`, `coupon_used_up`, `coupon_already_used` (the student paid for an order with it before), `course_already_enrolled`, `course_not_found` (unknown, or not on sale; `message` has the id).

After a successful order:

- **Cart:** it does not change yet. When the order becomes `SUCCESS`, its courses are removed, also "buy later" ones.
- **Older unpaid orders:** those with one of the same courses, or with the same coupon, are cancelled (`FAILURE`). Only the new one can be paid.
- **Time to pay:** 15 minutes. Then the order becomes `FAILURE` within about a minute, and its coupon can be used again.
- **Total of 0:** the order needs no payment. It becomes `SUCCESS` and the student is enrolled in the background. Get the order from `GET /orders/user` and skip the payment when its `total_price` is `0`. Do not decide this from a total calculated on the website, because a promotion may just have started or ended.
- **Coupon that saves nothing:** when the promotion prices already add up to `0`, the order shows `"No coupon"` and the student can still use the coupon later.

### GET `/api/v1/orders/user`

Orders of the logged-in student, newest first. **Access:** Student.

**Response:** list of Order

```json
{
  "status": "200",
  "message": "success",
  "data": [
    {
      "id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5",
      "student": "student@example.com",
      "coupon": "SAVE20",
      "created_at": "2026-12-23T15:21:37Z",
      "status": "PENDING",
      "failure_code": null,
      "order_details": [
        {
          "id": 1,
          "course": {
            "id": 1,
            "title": "Spring Boot",
            "headline": "Build REST APIs",
            "description": "Full description",
            "level": "Beginner",
            "image": "https://example.com/image.png"
          },
          "price": 200000,
          "final_price": 160000
        }
      ],
      "total_price": 160000
    }
  ]
}
```

### GET `/api/v1/orders/user/status/{status}`

**Access:** Student. **Path:** `status` = order status.

**Response:** list of Order

```json
{
  "status": "200",
  "message": "success",
  "data": [
    {
      "id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5",
      "student": "student@example.com",
      "coupon": "SAVE20",
      "created_at": "2026-12-23T15:21:37Z",
      "status": "PENDING",
      "failure_code": null,
      "order_details": [
        {
          "id": 1,
          "course": {
            "id": 1,
            "title": "Spring Boot",
            "headline": "Build REST APIs",
            "description": "Full description",
            "level": "Beginner",
            "image": "https://example.com/image.png"
          },
          "price": 200000,
          "final_price": 160000
        }
      ],
      "total_price": 160000
    }
  ]
}
```

### GET `/api/v1/orders/{orderId}/status`

For polling while the student pays, for example every 3 seconds. Stop when `status` is no longer `PENDING`. **Access:** Student.

**Response**

```json
{ "status": "200", "message": "success", "data": { "status": "FAILURE", "failure_code": "UNDER_REVIEW" } }
```

**Errors:** `order_not_found` (unknown, or another student's order), `bad_request` (malformed id)

### GET `/api/v1/orders/beseller-courses`

Best-selling courses on sale, by number of sales. Unpaid and failed orders do not count. A course that was taken down can stay in the list for up to 5 minutes. The path is spelled `beseller`. **Access:** Public

**Response:** list of up to 15 [CourseCard](#coursecard)

```json
{
  "status": "200",
  "message": "success",
  "data": [
    {
      "id": 1,
      "title": "Spring Boot",
      "headline": "Build REST APIs",
      "level": "Beginner",
      "slug": "spring-boot",
      "total_duration_course": 125,
      "total_lectures": 2,
      "average_rating": 0.0,
      "rating_count": 0,
      "image": "https://example.com/image.png",
      "price": 200000,
      "discounted_price": 200000,
      "free": false,
      "created_by": "In Structor"
    }
  ]
}
```

### GET `/api/v1/admin/orders/paging`

**Access:** Admin

| Query | Type | Required | Notes |
|---|---|---|---|
| `pageNum`, `pageSize` | integer | No | |
| `from`, `to` | string | No | Order time from and to, both included. Local times, `yyyy-MM-ddTHH:mm:ss`. Each can be used alone |
| `timezone` | string | No | Time zone of `from` and `to`. Without it, that of the account. See [Dates](#dates) |
| `status` | enum | No | |
| `orderId` | string (UUID) | No | |

**Response:** Page of Order. Only this list also has `reason_failed`, which can be an internal note of an admin.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5",
        "student": "student@example.com",
        "coupon": "SAVE20",
        "created_at": "2026-12-23T15:21:37Z",
        "status": "PENDING",
        "failure_code": null,
        "reason_failed": null,
        "order_details": [
          {
            "id": 1,
            "course": {
              "id": 1,
              "title": "Spring Boot",
              "headline": "Build REST APIs",
              "description": "Full description",
              "level": "Beginner",
              "image": "https://example.com/image.png"
            },
            "price": 200000,
            "final_price": 160000
          }
        ],
        "total_price": 160000
      }
    ]
  }
}
```

**Errors:** `bad_request` (an invalid time or time zone, or `from` after `to`), `invalid_enum_value`

### PUT `/api/v1/admin/orders/{orderId}/status`

Cancels a `PENDING` order. No other change is possible: only a payment makes an order `SUCCESS`.

**Access:** Admin

| Field | Type | Required | Validation |
|---|---|---|---|
| `status` | enum | Yes | `FAILURE` |
| `reason` | string | Yes | 1 to 255 characters. Students do not see it |

```json
{ "status": "FAILURE", "reason": "Cancelled by customer" }
```

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `bad_request`, `invalid_enum_value`, `order_not_found`, `invalid_order_status` (not `PENDING`, another status than `FAILURE`, or the money has already arrived)

---

## 12. Payments

Students pay through VNPay or with a bank transfer. Offer the choice **before** sending them to VNPay: cancelling there makes the order fail, and the student has to order again.

**Access:** Student for the first three endpoints, Admin for those under `/admin/payments`.

**VNPay**

1. `POST /orders` returns the order id. If the `total_price` of that order is `0`, stop here: it is already complete.
2. `POST /payments/vn-pay` returns `payment_url`. Send the user there. The link expires together with the order, 15 minutes after the order was placed, not after the link was requested.
3. VNPay sends the user back to the return page configured on the server, with `vnp_*` query parameters.
4. That page passes **all** the parameters, unchanged, to `GET /payments/vn-pay-callback`.
5. On success, the order becomes `SUCCESS` and the student is enrolled. This happens in the background, so allow a short delay before reloading.

**Bank transfer**

1. `POST /orders`, as above.
2. `POST /payments/sepay` returns a QR code and the details of the transfer. Show both, with a countdown to `expires_at`. The student has to keep `content` exactly as it is.
3. Call `GET /orders/{orderId}/status` about every 3 seconds, until `status` is no longer `PENDING`.
4. Hide the QR code when the time is up.

For free courses, use `POST /learning-course` instead of an order.

### POST `/api/v1/payments/vn-pay`

| Field | Type | Required | Validation |
|---|---|---|---|
| `order_id` | string (UUID) | Yes | Not null. An unpaid order of the logged-in student |
| `bank_code` | string | No | VNPay bank code, for example `NCB`. Omit to let the user choose |

```json
{ "order_id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5", "bank_code": "NCB" }
```

**Response:** the payment URL

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "code": "ok",
    "message": "success",
    "payment_url": "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?vnp_Amount=16000000&..."
  }
}
```

**Errors:** `bad_request`, `payment_not_found`, `payment_already_processed` (paid, failed or nothing to pay), `order_expired` (not paid within 15 minutes). After a failed payment or an expired order, create a new order.

If VNPay still confirms a payment after the order expired, the order becomes `SUCCESS` and the student is enrolled.

### POST `/api/v1/payments/sepay`

| Field | Type | Required | Validation |
|---|---|---|---|
| `order_id` | string (UUID) | Yes | Not null. An unpaid order of the logged-in student |

**Response:** the same for every call with this order

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "qr_url": "https://vietqr.app/img?acc=0123499999&bank=TPBank&amount=396000&des=EL7K2M9QX4TB",
    "bank": "TPBank",
    "account_number": "0123499999",
    "account_name": "NGUYEN VAN A",
    "amount": 396000,
    "content": "EL7K2M9QX4TB",
    "expires_at": "2026-12-27T03:30:00Z"
  }
}
```

`qr_url` is an image. Its size and look are up to `vietqr.app`, so also show the other fields as text.

**Errors:** the same as for `POST /payments/vn-pay`

A transfer with a wrong amount makes the order `FAILURE` with `UNDER_REVIEW`. A transfer that arrives late still completes the order.

### GET `/api/v1/payments/vn-pay-callback`

**Query:** every `vnp_*` parameter received from VNPay. Changing or dropping one breaks the signature.

**Response:** payment succeeded. Repeating the call is safe.

```json
{
  "status": "200",
  "message": "success",
  "data": { "code": "00", "message": "Success", "payment_url": "" }
}
```

**Errors:** `payment_failed` (the user cancelled or the payment was refused), `payment_invalid` (wrong signature, amount or transaction), `payment_under_review` (tell the student to wait and not to pay again)

`GET /api/v1/payments/vn-pay-ipn` is called by VNPay's servers, and `POST /api/v1/payments/sepay-webhook` by SePay. Clients must not use them.

### GET `/api/v1/admin/payments/reviews`

Payments that an admin has to check, oldest first. **Query:** `pageNum`, `pageSize`.

**Response:** Page of

```json
{
  "payment_id": "01a2b656-d651-7f02-8b3d-91c4e07a52f6",
  "order_id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5",
  "student_email": "student@example.com",
  "method": "SEPAY",
  "amount": 396000,
  "received_amount": 390000,
  "reason": "AMOUNT_MISMATCH",
  "txn_ref": "fb79a3acbeb04a7da1e3fe58e66e075e",
  "bank_tran_no": "FT26361000001",
  "result_at": "2026-12-27T03:15:30Z"
}
```

- `reason`: `SUSPECTED_FRAUD`, `REVERSED` (the bank took the money, but VNPay has no successful transaction), `AMOUNT_MISMATCH` or `NO_ANSWER` (VNPay could not be asked).
- `received_amount` is the total of the bank transfers with a wrong amount, or `null` without one.
- `bank_tran_no` can be `null`. On VNPay's merchant portal, search for `txn_ref`.

### PUT `/api/v1/admin/payments/{paymentId}/review`

```json
{ "decision": "ACCEPT" }
```

- `ACCEPT`: the full amount was received. The order becomes `SUCCESS`.
- `CLOSE`: the money was not received, or was paid back. The order stays `FAILURE`.

**Response:** No content.

**Errors:** `bad_request`, `invalid_enum_value`, `payment_not_found`, `payment_not_in_review`

### GET `/api/v1/admin/payments/transactions`

Money that the system could not use for an order, oldest first. **Query:** `pageNum`, `pageSize`.

**Response:** Page of

```json
{
  "id": 5,
  "provider": "SEPAY",
  "reason": "NO_CODE",
  "amount": 396000,
  "content": "chuyen tien mua khoa hoc",
  "reference_code": "FT26361000001",
  "order_id": null,
  "paid_at": "2026-12-27T03:21:37Z"
}
```

| `reason` | Meaning | Possible decisions |
|---|---|---|
| `NO_CODE` | No known payment code, or several | `ASSIGN`, `CLOSE` |
| `ALREADY_PAID` | The order was already paid. Pay this money back | `CLOSE` |
| `PROCESSING_FAILED` | The system failed to handle it for 15 minutes | `ASSIGN`, `CLOSE` |

### PUT `/api/v1/admin/payments/transactions/{transactionId}`

```json
{ "decision": "ASSIGN", "order_id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5" }
```

- `ASSIGN`: use the money for this order, as if the student had written the right code. `order_id` is required.
- `CLOSE`: the money was paid back, or has nothing to do with courses. No order changes.

**Response:** No content.

**Errors:** `bad_request` (also `ASSIGN` for `ALREADY_PAID`), `invalid_enum_value`, `transaction_not_found` (unknown, or already handled), `payment_not_found`, `payment_already_processed` (the order is paid)

### GET `/api/v1/admin/payments/refunds`

Money that has to be paid back because the student already owned a course, oldest first. **Query:** `pageNum`, `pageSize`.

**Response:** Page of

```json
{
  "payment_id": "01a2b656-d651-7f02-8b3d-91c4e07a52f6",
  "order_id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5",
  "student_email": "student@example.com",
  "method": "VNPAY",
  "amount": 396000,
  "refund_amount": 126000,
  "pay_date": "2026-12-27T03:10:00Z",
  "bank_tran_no": "VNP14514775"
}
```

### PUT `/api/v1/admin/payments/{paymentId}/refunded`

Marks the money as paid back. No body. Repeating the call is safe.

**Response:** No content.

**Errors:** `payment_not_found`, `payment_not_refundable`

---

## 13. Learning progress

**Access** for every endpoint in this section: Student

### GET `/api/v1/learning-course/student`

Enrolled courses, the last used one first.

**Response:** list of enrolled courses

```json
{
  "status": "200",
  "message": "success",
  "data": [
    {
      "id": 1,
      "review": {
        "id": 1,
        "content": "Great course",
        "rating_star": 4,
        "status": "PUBLISHED",
        "updated_at": "2026-12-23T15:21:41Z",
        "reason": ""
      },
      "course": {
        "id": 1,
        "title": "Spring Boot",
        "headline": "Build REST APIs",
        "level": "Beginner",
        "slug": "spring-boot",
        "total_duration_course": 125,
        "total_lectures": 2,
        "average_rating": 0.0,
        "rating_count": 0,
        "image": "https://example.com/image.png",
        "price": 200000,
        "discounted_price": 200000,
        "free": false,
        "created_by": "In Structor"
      },
      "percent_finished": 50,
      "enrolled_at": "2026-12-20T08:00:00Z",
      "certificate_status": "IN_PROGRESS",
      "certificate_code": null
    }
  ]
}
```

- `course` is a [CourseCard](#coursecard).
- `review` is the student's own review, or `null`.
- `percent_finished` is 0 to 100, rounded down. It counts finished lectures and quizzes, without deleted ones and without quizzes that have no question to grade.
- `enrolled_at` can be `null` for old enrollments.
- `certificate_code` is only set when `certificate_status` is `ISSUED`:

| `certificate_status` | Meaning |
|---|---|
| `NOT_AVAILABLE` | The course has no quiz to grade, so it offers no certificate |
| `IN_PROGRESS` | Lectures or quizzes are still unfinished |
| `READY` | Everything is finished. Get it with [`POST /certificates`](#24-certificates) |
| `ISSUED` | The student has the certificate |
| `REVOKED` | An admin took it back |

### POST `/api/v1/learning-course`

Enrols in a **free** course. **Query:** `courseId` (required). No body.

**Response:** No content, also when already enrolled

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `course_not_found` (unknown, or not on sale), `course_not_free`

### POST `/api/v1/learning-lectures`

Saves the progress on a lecture. Call it regularly while the video plays, at least every 60 seconds, and when it is paused or closed.

| Field | Type | Required | Validation |
|---|---|---|---|
| `lecture_id` | integer | Yes | Existing lecture |
| `watching_second` | integer | Yes | Current position in seconds, 0 or more |
| `finished` | boolean | Yes | Only used for a lecture without a video |

```json
{ "lecture_id": 1, "watching_second": 60, "finished": false }
```

**Response:** the saved progress

```json
{
  "status": "200",
  "message": "success",
  "data": { "finished": false, "watching_second": 60, "watched_second": 45 }
}
```

- **Lecture with a video:** the server decides. It is finished once `watched_second` reaches 90% of the duration.
- **How `watched_second` grows:** the first save adds nothing. Every later one adds the time played since the save before, at most at double speed and at most 120 seconds. Skipping forward adds nothing for the skipped part, so save less than 60 seconds apart to count all of a video at double speed.
- **Lecture without a video:** send `finished: true` when the student has read it.
- A finished lecture stays finished. Use `finished` from the response, not your own value.

**Errors:** `bad_request`, `lecture_not_found`, `course_not_enrolled`

### POST `/api/v1/learning-quizzes/{quizId}/attempts`

Checks the answers of a student. The quiz is finished with a score of 80 or more. Students can try as often as they want.

| Field | Type | Required | Validation |
|---|---|---|---|
| `answers` | object[] | Yes | Each question at most once |
| `answers[].question_id` | integer | Yes | Question of this quiz |
| `answers[].answer_ids` | integer[] | No | Chosen answers of this question |

```json
{
  "answers": [
    { "question_id": 1, "answer_ids": [1] }
  ]
}
```

**Response:** the result

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "score": 100,
    "passed": true,
    "finished": true,
    "correct_count": 1,
    "question_count": 1,
    "questions": [
      {
        "question_id": 1,
        "correct": true,
        "answers": [
          { "id": 1, "correct": true, "reason": "Basic math" },
          { "id": 2, "correct": false, "reason": "" }
        ]
      }
    ]
  }
}
```

- `score` is 0 to 100, rounded down. `passed` is about this attempt. `finished` stays `true` after a later attempt that failed.
- `answers` with the solution is only present once the quiz is finished. Before that, the student only sees which questions were right.
- A question that is left out counts as wrong. A `MULTIPLE_CHOICE` question is right only with every correct answer and no wrong one.
- Questions without a correct answer do not count and are left out of the result.

**Errors:** `bad_request`, `quiz_not_found`, `course_not_enrolled`, `question_not_found`, `answer_not_found`, `quiz_not_gradable` (no question has a correct answer)

---

## 14. Notes

**Access** for every endpoint in this section: Student

**Note** (object inside `data`)

```json
{ "id": 1, "content": "Remember this", "second": "12", "lecture_id": 1, "lecture_title": "What is Spring?" }
```

`second` is the video position. It is a **number in requests but a string in responses**.

### GET `/api/v1/notes/section/{sectionId}`

**Response:** list of the student's Notes in the section, by lecture and position

```json
{
  "status": "200",
  "message": "success",
  "data": [{"id": 1, "content": "Remember this", "second": "12", "lecture_id": 1, "lecture_title": "What is Spring?"}]
}
```

### GET `/api/v1/notes/course/{courseId}`

**Response:** list of the student's Notes in the course, by section, lecture and position

```json
{
  "status": "200",
  "message": "success",
  "data": [{"id": 1, "content": "Remember this", "second": "12", "lecture_id": 1, "lecture_title": "What is Spring?"}]
}
```

### POST `/api/v1/notes`

| Field | Type | Required | Validation |
|---|---|---|---|
| `content` | string | Yes | Not blank, max 500 |
| `second` | integer | Yes | 0 or more |
| `lecture_id` | integer | Yes | Existing lecture |

```json
{ "content": "Remember this", "second": 12, "lecture_id": 1 }
```

**Response:** Note.

```json
{
  "status": "200",
  "message": "success",
  "data": { "id": 1, "content": "Remember this", "second": "12", "lecture_id": 1, "lecture_title": "What is Spring?" }
}
```

**Errors:** `bad_request`, `lecture_not_found`, `course_not_enrolled`

### PUT `/api/v1/notes`

The id goes in the body, not in the path. The lecture cannot be changed.

| Field | Type | Required | Validation |
|---|---|---|---|
| `id` | integer | Yes | Existing note |
| `content` | string | Yes | Not blank, max 500 |
| `second` | integer | Yes | 0 or more |

```json
{ "id": 1, "content": "Updated note", "second": 13 }
```

**Response:** Note.

```json
{
  "status": "200",
  "message": "success",
  "data": { "id": 1, "content": "Updated note", "second": "13", "lecture_id": 1, "lecture_title": "What is Spring?" }
}
```

**Errors:** `bad_request`, `note_not_found`, `unauthorized` (another student's note), `course_not_enrolled`

### DELETE `/api/v1/notes/{id}`

**Response:** No content, also when the id does not exist.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `unauthorized` (another student's note)

---

## 15. Reviews

**Review** (object inside `data`)

```json
{
  "id": 1,
  "content": "Great course",
  "rating_star": 4,
  "student": {
    "id": 1,
    "first_name": "An",
    "last_name": "Tran",
    "email": "student@example.com",
    "photo": "",
    "role": "ROLE_STUDENT"
  },
  "created_at": "2026-12-23T15:21:41Z",
  "updated_at": "2026-12-23T15:21:41Z",
  "status": "UNDER_REVIEW",
  "reason": ""
}
```

`student` is a [UserSummary](#usersummary). `reason` is why an admin last refused the review. It stays when the student edits or submits the review again, and is `""` after an approval.

### GET `/api/v1/reviews/search/{courseId}`

**Access:** Public

| Query | Type | Required | Notes |
|---|---|---|---|
| `pageNum` | integer | No | Default `0` |
| `pageSize` | integer | No | Default `4`, at most `50` |
| `ratingStar` | integer | No | 1 to 5, exact match |
| `sortDir` | string | No | By creation date. `desc` (default) or `asc` |

**Response:** a page of Review with the rating distribution. `student` has no `email`, and `reason` is always `""`

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 4,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 1,
        "content": "Great course",
        "rating_star": 4,
        "student": {
          "id": 1,
          "first_name": "An",
          "last_name": "Tran",
          "photo": "",
          "role": "ROLE_STUDENT"
        },
        "created_at": "2026-12-23T15:21:41Z",
        "updated_at": "2026-12-23T15:21:41Z",
        "status": "PUBLISHED",
        "reason": ""
      }
    ],
    "percent_five_star": 0,
    "percent_four_star": 100,
    "percent_three_star": 0,
    "percent_two_star": 0,
    "percent_one_star": 0
  }
}
```

Only `PUBLISHED` reviews are returned and counted in the percentages. To recognise the student's own review, compare `student.id`.

### POST `/api/v1/reviews`

**Access:** Student

| Field | Type | Required | Validation |
|---|---|---|---|
| `course_id` | integer | Yes | Existing course that the student is enrolled in |
| `content` | string | Yes | Not blank, max 2000 |
| `rating_star` | integer | Yes | 1 to 5 |

```json
{ "course_id": 1, "content": "Great course", "rating_star": 5 }
```

**Response:** Review, with `status` = `UNDER_REVIEW`

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "content": "Great course",
    "rating_star": 5,
    "student": {
      "id": 1,
      "first_name": "An",
      "last_name": "Tran",
      "email": "student@example.com",
      "photo": "",
      "role": "ROLE_STUDENT"
    },
    "created_at": "2026-12-23T15:21:41Z",
    "updated_at": "2026-12-23T15:21:41Z",
    "status": "UNDER_REVIEW",
    "reason": ""
  }
}
```

**Errors:** `bad_request`, `course_not_found`, `course_not_enrolled`, `unauthorized` (not a student), `review_already_exists`

A student has one review per course, whatever its status. A second one returns `review_already_exists`. `review` in `GET /learning-course/student` is the existing one. Check it first, and update it if it exists.

### PUT `/api/v1/reviews/{id}`

**Access:** Student, own review only

| Field | Type | Required | Validation |
|---|---|---|---|
| `content` | string | Yes | Not blank, max 2000 |
| `rating_star` | integer | Yes | 1 to 5 |

```json
{ "content": "Great course", "rating_star": 4 }
```

**Response:** Review. Editing a `PUBLISHED` review sets it to `UNDER_REVIEW`, so it is hidden until an admin approves it again. An `UNPUBLISHED` review stays refused: call the status endpoint to send it for review again.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "content": "Great course",
    "rating_star": 4,
    "student": {
      "id": 1,
      "first_name": "An",
      "last_name": "Tran",
      "email": "student@example.com",
      "photo": "",
      "role": "ROLE_STUDENT"
    },
    "created_at": "2026-12-23T15:21:41Z",
    "updated_at": "2026-12-23T15:21:41Z",
    "status": "UNDER_REVIEW",
    "reason": ""
  }
}
```

**Errors:** `bad_request`, `review_not_found`, `unauthorized` (another student's review), `course_not_enrolled`

### PUT `/api/v1/admin/reviews/{id}/status`

**Access:** Admin (any status), Student (own review, only to `UNDER_REVIEW`)

| Field | Type | Required | Validation |
|---|---|---|---|
| `status` | enum | Yes | Review status |
| `reason` | string | For `UNPUBLISHED` | Not blank, max 255. Ignored for other statuses |

```json
{ "status": "UNPUBLISHED", "reason": "Inappropriate language" }
```

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `bad_request` (missing `status`, or an invalid `reason`), `review_not_found`, `unauthorized`, `course_not_enrolled`, `invalid_enum_value`

### GET `/api/v1/admin/reviews/paging`

**Access:** Admin. **Query:** `pageNum`, `pageSize` (default `20`, at most `50`), `keyword` (optional, content), `status` (optional)

**Response:** Page of reviews, last updated first. `reason` is why the review was last refused, or `""`

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 1,
        "content": "Great course",
        "rating_star": 4,
        "student": {
          "id": 1,
          "first_name": "An",
          "last_name": "Tran",
          "email": "student@example.com",
          "photo": "",
          "role": "ROLE_STUDENT"
        },
        "course": {
          "id": 1,
          "title": "Spring Boot",
          "headline": "Build REST APIs",
          "description": "Full description",
          "level": "Beginner",
          "image": "https://example.com/image.png"
        },
        "created_at": "2026-12-23T15:21:41Z",
        "updated_at": "2026-12-23T15:21:41Z",
        "status": "UNDER_REVIEW",
        "reason": ""
      }
    ]
  }
}
```

`student` is a [UserSummary](#usersummary) and `course` a [CourseBrief](#coursebrief).

---

## 16. Lecture Q&A

Enrolled students, the course owner and admins can read. Enrolled students ask questions and answer with `student-answer`. The course owner and admins answer with `user-answer`. Using the wrong one for your role returns `unauthorized`.

Text is returned exactly as entered and can contain HTML, so escape it before you show it.

**LectureQuestion** (object inside `data`)

```json
{
  "id": 1,
  "title": "How does injection work?",
  "description": "I do not understand 02:10",
  "student": {
    "id": 1,
    "first_name": "An",
    "last_name": "Tran",
    "photo": "",
    "role": "ROLE_STUDENT"
  },
  "lecture": { "id": 1, "title": "What is Spring?", "section_id": 1 },
  "created_at": "2026-12-23T15:21:41Z",
  "updated_at": "2026-12-23T15:21:41Z",
  "answers": [
    {
      "id": 1,
      "content": "See the next lecture",
      "created_at": "2026-12-23T15:21:41Z",
      "updated_at": "2026-12-23T15:21:41Z",
      "user": {
        "id": 1,
        "first_name": "An",
        "last_name": "Tran",
        "photo": "",
        "role": "ROLE_STUDENT"
      }
    },
    {
      "id": 1,
      "content": "You can use constructor injection",
      "created_at": "2026-12-23T15:21:41Z",
      "updated_at": "2026-12-23T15:21:41Z",
      "user": {
        "id": 2,
        "first_name": "In",
        "last_name": "Structor",
        "photo": "",
        "role": "ROLE_INSTRUCTOR"
      }
    }
  ]
}
```

`student` is a [UserSummary](#usersummary) without `email`, also for admins. `answers` has all answers, oldest first, and is only present in the GET endpoints. `description` is `null` when it was left out.

**Answer** (object inside `data`)

```json
{
  "id": 1,
  "content": "See the next lecture",
  "created_at": "2026-12-23T15:21:41Z",
  "updated_at": "2026-12-23T15:21:41Z",
  "user": {
    "id": 1,
    "first_name": "An",
    "last_name": "Tran",
    "photo": "",
    "role": "ROLE_STUDENT"
  }
}
```

`user` is a [UserSummary](#usersummary) without `email`. A student and a staff account can also have the same `id`: to recognise the user's own posts, compare both `id` and `role`. In `answers`, a student answer and an instructor answer can have the same `id`. Use `user.role` to tell them apart and to choose the right update or delete endpoint.

### GET `/api/v1/question-lecture/lectures/{lectureId}`

### GET `/api/v1/question-lecture/section/{sectionId}`

### GET `/api/v1/question-lecture/course/{courseId}`

**Access:** Student (enrolled in the course), Instructor (own course), Admin. **Query:** `pageNum`, `pageSize` (default `20`, at most `50`)

**Response:** Page of LectureQuestion with answers, newest question first. Questions of deleted lectures are left out. An unknown id returns an empty page.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 1,
        "title": "How does injection work?",
        "description": "I do not understand 02:10",
        "student": {
          "id": 1,
          "first_name": "An",
          "last_name": "Tran",
          "photo": "",
          "role": "ROLE_STUDENT"
        },
        "lecture": { "id": 1, "title": "What is Spring?", "section_id": 1 },
        "created_at": "2026-12-23T15:21:41Z",
        "updated_at": "2026-12-23T15:21:41Z",
        "answers": [
          {
            "id": 1,
            "content": "See the next lecture",
            "created_at": "2026-12-23T15:21:41Z",
            "updated_at": "2026-12-23T15:21:41Z",
            "user": {
              "id": 1,
              "first_name": "An",
              "last_name": "Tran",
              "photo": "",
              "role": "ROLE_STUDENT"
            }
          },
          {
            "id": 1,
            "content": "You can use constructor injection",
            "created_at": "2026-12-23T15:21:41Z",
            "updated_at": "2026-12-23T15:21:41Z",
            "user": {
              "id": 2,
              "first_name": "In",
              "last_name": "Structor",
              "photo": "",
              "role": "ROLE_INSTRUCTOR"
            }
          }
        ]
      }
    ]
  }
}
```

**Errors:** `bad_request` (invalid page), `course_not_enrolled`, `unauthorized` (another owner's course)

### GET `/api/v1/question-lecture/{id}`

**Access:** the same as for the lists. Use it to open a question from a [notification](#22-notifications), because the question may not be on the first page.

**Response:** one LectureQuestion with answers

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "How does injection work?",
    "description": "I do not understand 02:10",
    "student": {
      "id": 1,
      "first_name": "An",
      "last_name": "Tran",
      "photo": "",
      "role": "ROLE_STUDENT"
    },
    "lecture": { "id": 1, "title": "What is Spring?", "section_id": 1 },
    "created_at": "2026-12-23T15:21:41Z",
    "updated_at": "2026-12-23T15:21:41Z",
    "answers": [
      {
        "id": 1,
        "content": "See the next lecture",
        "created_at": "2026-12-23T15:21:41Z",
        "updated_at": "2026-12-23T15:21:41Z",
        "user": {
          "id": 1,
          "first_name": "An",
          "last_name": "Tran",
          "photo": "",
          "role": "ROLE_STUDENT"
        }
      },
      {
        "id": 1,
        "content": "You can use constructor injection",
        "created_at": "2026-12-23T15:21:41Z",
        "updated_at": "2026-12-23T15:21:41Z",
        "user": {
          "id": 2,
          "first_name": "In",
          "last_name": "Structor",
          "photo": "",
          "role": "ROLE_INSTRUCTOR"
        }
      }
    ]
  }
}
```

**Errors:** `question_lecture_not_found` (also when its lecture was deleted), `course_not_enrolled`, `unauthorized`

### POST `/api/v1/question-lecture`

**Access:** Student

| Field | Type | Required | Validation |
|---|---|---|---|
| `title` | string | Yes | Not blank, max 255 |
| `description` | string | No | Max 5000 |
| `lecture_id` | integer | Yes | Existing lecture |

```json
{ "title": "How does injection work?", "description": "I do not understand 02:10", "lecture_id": 1 }
```

**Response:** LectureQuestion without `answers`.

**Errors:** `bad_request`, `lecture_not_found`, `course_not_enrolled`, `unauthorized` (not a student), `too_many_requests`

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "How does injection work?",
    "description": "I do not understand 02:10",
    "student": {
      "id": 1,
      "first_name": "An",
      "last_name": "Tran",
      "photo": "",
      "role": "ROLE_STUDENT"
    },
    "lecture": { "id": 1, "title": "What is Spring?", "section_id": 1 },
    "created_at": "2026-12-23T15:21:41Z",
    "updated_at": "2026-12-23T15:21:41Z"
  }
}
```

### PUT `/api/v1/question-lecture/{id}`

**Access:** Student, own question only. **Request:** `title` and `description` as above. The lecture cannot be changed, so a `lecture_id` is ignored.

**Response:** LectureQuestion without `answers`.

**Errors:** `bad_request`, `question_lecture_not_found`, `unauthorized`, `course_not_enrolled`

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "How does injection work?",
    "description": "I do not understand 02:10",
    "student": {
      "id": 1,
      "first_name": "An",
      "last_name": "Tran",
      "photo": "",
      "role": "ROLE_STUDENT"
    },
    "lecture": { "id": 1, "title": "What is Spring?", "section_id": 1 },
    "created_at": "2026-12-23T15:21:41Z",
    "updated_at": "2026-12-23T15:21:41Z"
  }
}
```

### DELETE `/api/v1/question-lecture/{id}`

**Access:** Student (own question), Admin (any).

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `question_already_answered`, `unauthorized`, `question_lecture_not_found`

### POST `/api/v1/student-answer`

**Access:** Student

### POST `/api/v1/user-answer`

**Access:** Admin, Instructor

Both take the same request:

| Field | Type | Required | Validation |
|---|---|---|---|
| `content` | string | Yes | Not blank, max 5000 |
| `question_lecture_id` | integer | Yes | Existing LectureQuestion |

```json
{ "content": "See the next lecture", "question_lecture_id": 1 }
```

**Response:** Answer, with `user` as its author.

**Errors:** `bad_request`, `question_lecture_not_found`, `unauthorized`. For students also `course_not_enrolled` and `too_many_requests`

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "content": "See the next lecture",
    "created_at": "2026-12-23T15:21:41Z",
    "updated_at": "2026-12-23T15:21:41Z",
    "user": {
      "id": 1,
      "first_name": "An",
      "last_name": "Tran",
      "photo": "",
      "role": "ROLE_STUDENT"
    }
  }
}
```

### PUT `/api/v1/student-answer/{id}`

### PUT `/api/v1/user-answer/{id}`

**Access:** the author of the answer only

**Request:** `content` only, as above. A `question_lecture_id` is ignored.

```json
{ "content": "See lecture 3" }
```

**Response:** Answer.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "content": "See lecture 3",
    "created_at": "2026-12-23T15:21:41Z",
    "updated_at": "2026-12-23T15:21:41Z",
    "user": {
      "id": 1,
      "first_name": "An",
      "last_name": "Tran",
      "photo": "",
      "role": "ROLE_STUDENT"
    }
  }
}
```

**Errors:** `bad_request`, `answer_not_found`, `unauthorized`, `course_not_enrolled`

### DELETE `/api/v1/student-answer/{id}`

### DELETE `/api/v1/user-answer/{id}`

**Access:** the author of the answer, or Admin

**Response:** No content, also when the id does not exist.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `unauthorized`

---

## 17. Realtime Q&A (WebSocket)

STOMP over WebSocket. Send the access token in the `Authorization: Bearer <token>` header of the STOMP `CONNECT` command, not of the HTTP request. Wait for `CONNECTED` before you subscribe, as STOMP libraries do.

| Purpose | Value |
|---|---|
| WebSocket endpoint | `/ws` |
| SockJS endpoint | `/sockjs/ws` |
| Subscribe | `/topic/questions/{questionId}`: enrolled students, the course owner and admins |
| Subscribe | `/user/queue/notifications`: every account, for its own [notifications](#22-notifications) |

These paths have no `/api/v1` prefix.

**Message** on `/topic/questions/{questionId}`: an Answer object, **without** the response envelope and without the author's `email`

```json
{
  "id": 1,
  "content": "See the next lecture",
  "created_at": "2026-12-23T15:21:41Z",
  "updated_at": "2026-12-23T15:21:41Z",
  "user": {
    "id": 1,
    "first_name": "An",
    "last_name": "Tran",
    "photo": "",
    "role": "ROLE_STUDENT"
  }
}
```

The server sends the message after `POST /student-answer` or `POST /user-answer` has saved the answer. Clients cannot send messages themselves. The author also receives the message if subscribed. Changing or deleting an answer sends nothing. Two answers created at nearly the same time can arrive in the wrong order.

**Errors** arrive as a STOMP `ERROR` command with the code in the `message` header. The server then closes the connection.

| Code | When |
|---|---|
| `unauthenticated` | No token in `CONNECT`, or another command before `CONNECT` |
| `invalid_token` | The token is wrong or expired, its session has ended, or the account is deactivated |
| `course_not_enrolled` | A student subscribes to a question of a course they are not enrolled in |
| `unauthorized` | An instructor subscribes to a question of another owner's course, or the client uses another channel, sends a message or connects twice |
| `question_lecture_not_found` | The question does not exist |

When the login session ends, for example after a logout, the server closes the connection within 1 minute without an `ERROR` command.

---

## 18. Statistics

**Access** for every endpoint in this section: Admin (whole platform), Instructor (own courses)

A **sale** is a course in a `SUCCESS` order that the student did not have yet. A course that was paid for twice is refunded, so it is not a second sale. Revenue is what students paid for the sales, after promotions and coupons. It belongs to the time the order succeeded.

Months, days, `from` and `to` are in the **time zone of the account**. There is no `timezone` parameter here. Names are in the `language` of the account. See [User](#user).

### GET `/api/v1/statistic/dashboard`

**Response:** the four totals

```json
{
  "status": "200",
  "message": "success",
  "data": { "total_orders": 2, "total_reviews": 2, "total_courses": 2, "total_students": 3 }
}
```

| Field | Admin | Instructor |
|---|---|---|
| `total_orders` | Orders with at least one sale | Orders with at least one sale of their own courses |
| `total_reviews` | Approved reviews | Approved reviews of their own courses |
| `total_courses` | All courses | Their own courses |
| `total_students` | Student accounts with a verified email | Different students of their own courses |

### GET `/api/v1/statistic/time`

Revenue over time. **Query:** `year` (required, 1 to 9999), `month` (optional, 1 to 12)

**Response:** list of periods

```json
{
  "status": "200",
  "message": "success",
  "data": [{"name": "Month 1", "total": 396000}, {"name": "Month 2", "total": 270000}]
}
```

- Without `month`: 12 items, from `Month 1`, or `Th 1` in Vietnamese.
- With `month`: one item per day of that month, from `Day 1`, or `Ngày 1` in Vietnamese.
- The items are in order, so you can also use their position instead of `name`.
- Periods without revenue are included with `0`.
- `total` is in VND.

**Errors:** `bad_request` (missing or invalid `year`), `invalid_month`

### GET `/api/v1/statistic/course`

Sales and revenue per course. **Query:** `from` and `to` (both required and both included, local times `yyyy-MM-ddTHH:mm:ss`)

**Response:** list of the courses with at least one sale, highest revenue first

```json
{
  "status": "200",
  "message": "success",
  "data": [{"course_id": 2, "course": "Spring Boot", "quantity": 2, "price": 540000}]
}
```

`quantity` is the number of sales. `price` is the total revenue of the course in VND.

**Errors:** `bad_request` (a missing or invalid date, or `from` after `to`)

### GET `/api/v1/statistic/time/export`

The same query parameters, numbers and errors as `/statistic/time`, and also `export_failed`.

**Response:** the file `statistics.xlsx` as binary, not the envelope

### GET `/api/v1/statistic/course/export`

The same query parameters, numbers and errors as `/statistic/course`, and also `export_failed`.

**Response:** the file `statistics.xlsx` as binary, not the envelope

For both exports, check the response `Content-Type`: `application/json` means an error in the usual envelope.

---

## 19. Media

Upload an image or a file first, then save the returned `url` in the related field (`photo`, `image`) or put it into a text. Videos have [their own steps](#lecture-videos).

- **Use it within 1 day.** Images and files whose link is in no field or text of the system for 1 day are deleted. A link that is only used elsewhere, such as in an email, does not count.
- **Storage can be full.** All videos, images and files share one [limit](#get-put-apiv1adminsettingsmedia-storage). When it is reached, every upload returns `media_storage_full`, also for a profile photo.

### POST `/api/v1/medias`

**Access:** Any user. Students can upload only images. **Content type:** `multipart/form-data`

| Field | Type | Required | Validation |
|---|---|---|---|
| `file` | file | Yes | Max 5 MB for `IMAGE`, 100 MB for `FILE` |
| `type` | string | Yes | `IMAGE` or `FILE`, case-insensitive |

The file's content type must match `type`: `image/*` for `IMAGE` (SVG is refused), anything except `video/*` for `FILE`.

**Response:** the stored file

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
    "url": "https://cdn.example.com/media/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
    "file_name": "photo.png"
  }
}
```

**Errors:** `unauthorized` (a student uploads a file), `media_type_not_allowed`, `max_upload_size_exceeded`, `media_storage_full`, `media_upload_failed`, `too_many_requests`

### POST `/api/v1/medias/presigned-upload`

Gets an address for uploading straight to storage. **Access:** Any user, with the same rules as above

| Field | Type | Required | Validation |
|---|---|---|---|
| `type` | string | Yes | Not blank. As above |
| `content_type` | string | Yes | Not blank. Must match `type`, as above |
| `content_length` | integer | Yes | Exact file size in bytes. Greater than 0, max 5 MB for `IMAGE`, 100 MB for `FILE` |

```json
{ "type": "IMAGE", "content_type": "image/png", "content_length": 1048576 }
```

**Response:** the upload address

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
    "upload_url": "https://bucket.s3.amazonaws.com/media/0b0c1c5e...",
    "headers": { "content-type": "image/png", "content-length": "1048576", "if-none-match": "*", "cache-control": "public, max-age=86400" },
    "url": "https://cdn.example.com/media/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
    "expires_at": "2026-12-23T15:30:48Z"
  }
}
```

Send the file with `PUT` to `upload_url` within 10 minutes, with every header in `headers` and without the `Authorization` header. Browsers send `content-length` themselves. Then save `url`.

**Errors:** `bad_request`, `unauthorized` (a student uploads a file), `media_type_not_allowed`, `max_upload_size_exceeded`, `media_storage_full`, `media_upload_failed`, `too_many_requests`

### GET `/api/v1/medias/{id}`

**Access:** Any user.

**Response:** string, the file URL. The server does not check that the file exists.

```json
{
  "status": "200",
  "message": "success",
  "data": "https://cdn.example.com/media/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11"
}
```

### GET `/api/v1/medias/download`

**Access:** Any user. **Query:** `fileUrl` (required, an `https` URL of an image or a file returned by this API, not of a video), `fileName` (required)

**Response:** the file as binary (`application/octet-stream`), not the envelope. Errors are returned as JSON.

**Errors:** `media_url_not_allowed`, `media_upload_failed`

### DELETE `/api/v1/medias/{id}`

**Access:** Admin.

**Response:** No content.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `media_upload_failed`

### Lecture videos

A video goes straight from the browser to storage. It is private: the `video_id` of a lecture is only an id, and playing the video needs a watch link.

**To add a video to a lecture:**

1. Call `POST /admin/videos`.
2. Send the file with `PUT` to `upload_url` within 10 minutes, with every header in `headers` and without the `Authorization` header. Browsers send `content-length` themselves. An interrupted upload starts again from step 1.
3. Call `POST /admin/videos/{id}/complete`.
4. Save the lecture with `"video": "<id>"` within 1 day. Videos that no lecture has used for 1 day are deleted.

**To play it,** call `GET /lectures/{id}/video` and use `url` as the source of the player. When the link has expired, the player cannot load more: call the API again and continue from the same position.

#### POST `/api/v1/admin/videos`

**Access:** Instructor, Admin.

| Field | Type | Required | Validation |
|---|---|---|---|
| `file_name` | string | Yes | Not blank, max 255 |
| `content_type` | string | Yes | `video/mp4` or `video/webm`. MP4 with H.264 and AAC plays in most browsers |
| `content_length` | integer | Yes | Exact file size in bytes. Greater than 0, max 250 MB. Admins can [change this](#get-put-apiv1adminsettingsmedia-storage) |

```json
{ "file_name": "intro.mp4", "content_type": "video/mp4", "content_length": 104857600 }
```

**Response:** the upload address

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
    "upload_url": "https://bucket.s3.ap-southeast-1.amazonaws.com/videos/0b0c1c5e-...?X-Amz-Signature=...",
    "headers": { "content-type": "video/mp4", "content-length": "104857600", "if-none-match": "*" },
    "expires_at": "2027-01-15T03:40:00Z"
  }
}
```

**Errors:** `bad_request`, `media_type_not_allowed`, `max_upload_size_exceeded`, `media_storage_full`, `media_upload_failed`, `too_many_requests`

#### POST `/api/v1/admin/videos/{id}/complete`

**Access:** The uploader, Admin. No body. Calling it again also succeeds.

```json
{
  "status": "200",
  "message": "success",
  "data": { "id": "0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11", "file_name": "intro.mp4", "size_bytes": 104857600 }
}
```

**Errors:** `video_not_found` (also for someone else's video), `video_not_uploaded` (the file is not there yet, call it again later), `media_upload_failed`

#### GET `/api/v1/lectures/{id}/video`

**Access:** Enrolled students, the course owner, Admin. Every call returns a new link.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "url": "https://cdn.example.com/videos/0b0c1c5e-...?Expires=1800000000&Signature=...&Key-Pair-Id=K2JCJMDEHXQW5F",
    "expires_at": "2027-01-15T07:30:00Z"
  }
}
```

**Errors:** `lecture_not_found`, `lecture_has_no_video`, `course_not_enrolled`, `unauthorized` (another instructor), `media_upload_failed` (the server cannot sign links)

---

## 20. Error codes

Errors specific to an endpoint are listed there. These can come from any endpoint:

| Code (`data`) | `status` | Meaning | Suggested handling |
|---|---|---|---|
| `unauthenticated` | 401 | No token | Go to login |
| `invalid_token` | 401 | Token expired or invalid, or its [session](#sessions) ended: logout, password or email change, deactivation, or ended from another device | Delete the token, go to login |
| `unauthorized` | 403 | Role not allowed | Show "no permission" |
| `too_many_requests` | 429 | Rate limit reached | Show `message` |
| `bad_request` | 400 | Validation failed, a value has the wrong type, or the body is not valid JSON | Show a form error |
| `invalid_enum_value` | 400 | Value not in the enum | Fix the request |
| `internal_error` | 400 | Unhandled case: missing query parameter, unknown URL, wrong method, or a server fault | Show a generic error |

`status` is always in the body, and HTTP itself returns 200. `account_locked` also has `status` `"429"`, and `course_not_enrolled` has `"403"`.

---

## 21. Known issues

Current server behaviour that affects the UI.

| Area | Behaviour | Workaround |
|---|---|---|
| `PUT /students/profile` | An invalid `gender` or date returns `internal_error` | Check them in the form |
| Lists of coupons, promotions, orders and `/admin/payments` | An invalid `pageNum` or `pageSize` returns `internal_error` | Send `pageNum` from 0 and `pageSize` from 1 |

---

## 22. Notifications

**Access** for the bell: every logged-in account, which only sees its own notifications.

### Notification object

```json
{
  "id": 57,
  "type": "NEW_ANSWER",
  "data": {
    "course_id": 12,
    "course_title": "Spring Boot",
    "course_slug": "spring-boot",
    "lecture_id": 40,
    "lecture_title": "Transactions",
    "question_id": 8,
    "question_title": "When does it roll back?",
    "actor_name": "Tran Thi B",
    "excerpt": "Only for unchecked exceptions by default."
  },
  "read": false,
  "created_at": "2027-01-15T10:30:00Z"
}
```

| `type` | `data` |
|---|---|
| `PURCHASE_COMPLETED` | `order_id`, `courses` with `id`, `title`, `slug` |
| `NEW_QUESTION`, `NEW_ANSWER` | As above. `excerpt` has at most 200 characters |
| `COURSE_REVIEWED` | `course_id`, `course_title`, `result` (`APPROVED`, `REFUSED`, `TAKEN_DOWN`), `reason` |
| `PAYMENT_ACTION_REQUIRED` | `kind` (`REFUND`, `REVIEW`, `TRANSACTION`), `payment_id`, `order_id`, `transaction_id`, `amount` |

A field without a value is `null`. The client writes the text in its own language. `data` contains what people wrote, so show it as text and never as HTML. Titles are from the time of the event, and the course or question may have been deleted since.

### GET `/api/v1/notifications`

**Query:** `pageNum` (default 0), `pageSize` (default 20, at most 50), `unread` (default `false`; `true` returns only unread ones)

**Response:** a page of Notification objects, newest first

### GET `/api/v1/notifications/unread-count`

**Response:** `{ "count": 3 }` as `data`

### PUT `/api/v1/notifications/{id}/read`

**Response:** `"204"`, also when it was already read

**Errors:** `notification_not_found`, also for a notification of another account

### PUT `/api/v1/notifications/read`

Marks all own notifications as read. **Response:** `"204"`

### Realtime

New notifications arrive on `/user/queue/notifications` as a Notification object without the response envelope, in every open tab. See [Realtime](#17-realtime-qa-websocket) for connecting. Messages sent while the connection was down are not repeated, so load the list again after reconnecting. Reading a notification in one tab is not sent to the others.

### GET, PUT `/api/v1/admin/settings/notifications`

**Access:** Admin

**Request and response `data`:** all 5 types with both switches

```json
{
  "purchase_completed": { "email": true, "realtime": true },
  "new_question": { "email": true, "realtime": true },
  "new_answer": { "email": true, "realtime": true },
  "course_reviewed": { "email": true, "realtime": true },
  "payment_action_required": { "email": true, "realtime": false }
}
```

With `realtime` off, the notification is neither pushed nor shown in the list.

**Errors:** `bad_request` when a type or a switch is missing or null

---

## 23. Account security: MFA and sessions

**Access** for every endpoint in this section: every logged-in account, for itself only.

### MFA

MFA is optional for every account. It uses an authenticator app such as Google Authenticator, with a new 6-digit code every 30 seconds.

**To turn it on:**

1. Call `POST /mfa/totp/setup` with the current password.
2. Show `otpauth_uri` as a QR code, and `secret` as text for typing it in. The website draws the QR code itself.
3. Call `POST /mfa/totp/confirm` with a code from the app, within 15 minutes. MFA is off until then.

From then on, every login needs a code, also with Google and GitHub: see [`POST /auth/mfa/verify`](#post-apiv1authmfaverify). Each code works only once, so the code of step 3 cannot be used to log in.

People who lost their phone ask an admin, who can [remove their MFA](#delete-apiv1adminstudentsidmfa).

### GET `/api/v1/mfa/totp`

**Response:** whether MFA is on

```json
{ "status": "200", "message": "success", "data": { "enabled": false } }
```

### POST `/api/v1/mfa/totp/setup`

| Field | Type | Required | Validation |
|---|---|---|---|
| `current_password` | string | Yes | Not blank |

```json
{ "current_password": "secret123" }
```

**Response:** the secret. It is returned only here. Calling it again before confirming replaces the secret.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "secret": "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP",
    "otpauth_uri": "otpauth://totp/Elearning:an%40example.com?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP&issuer=Elearning"
  }
}
```

**Errors:** `bad_request`, `current_password_incorrect`, `mfa_already_enabled`, `too_many_requests`

### POST `/api/v1/mfa/totp/confirm`

| Field | Type | Required | Validation |
|---|---|---|---|
| `code` | string | Yes | 6 digits |

```json
{ "code": "492039" }
```

**Response:** No content. MFA is on, all other devices are logged out, and the account gets an email.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `bad_request`, `invalid_code`, `mfa_not_enabled` (no setup, or it is older than 15 minutes: start again), `mfa_already_enabled`, `too_many_requests`

### POST `/api/v1/mfa/totp/disable`

| Field | Type | Required | Validation |
|---|---|---|---|
| `current_password` | string | Yes | Not blank |
| `code` | string | Yes | 6 digits |

```json
{ "current_password": "secret123", "code": "492039" }
```

**Response:** No content. Sessions stay.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `bad_request`, `current_password_incorrect`, `invalid_code`, `mfa_not_enabled`, `too_many_requests`

### Sessions

Every login creates a session that lasts 15 days. When a session ends, its token stops working and returns `invalid_token`.

| Action | Sessions that end |
|---|---|
| Logout | This one |
| Staff change their own password, or anyone turns MFA on | All others |
| Student changes their password or email | All. The response has a new token |
| Password reset by email, staff email change, deactivation, MFA removed by an admin, new password or email set by an admin | All |

### GET `/api/v1/sessions`

**Response:** list of the devices that are logged in, last used first

```json
{
  "status": "200",
  "message": "success",
  "data": [
    {
      "id": "6f1d7a52-1c0b-4c57-9f0e-2a4a8f6f3b10",
      "user_agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) ...",
      "ip_address": "203.0.113.7",
      "created_at": "2026-12-20T08:00:00Z",
      "last_seen_at": "2026-12-23T15:20:50Z",
      "expires_at": "2027-01-04T08:00:00Z",
      "current": true
    }
  ]
}
```

- `current` is `true` for the session of this request.
- `user_agent` can be `null`.
- `last_seen_at` is updated at most every 5 minutes.

### DELETE `/api/v1/sessions/{id}`

Logs out one device. With the id of the current session it is the same as a logout.

**Response:** No content

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `session_not_found` (unknown, already ended, or of another account)

### DELETE `/api/v1/sessions`

Logs out all other devices. The current session stays.

**Response:** No content, also when there are no others

```json
{ "status": "204", "message": "success", "data": null }
```

---

## 24. Certificates

A student gets a certificate for a course after finishing every lecture and every quiz. `certificate_status` in [`GET /learning-course/student`](#get-apiv1learning-coursestudent) says when it is ready.

**Certificate** (object inside `data`)

```json
{
  "code": "7KQ2M9XWPA4TRB6E",
  "student_name": "An Tran",
  "course_title": "Spring Boot",
  "instructor_name": "In Structor",
  "issued_at": "2026-12-23T15:20:50Z",
  "revoked": false
}
```

- The names and the title are those from the day it was issued.
- `code` has 16 capital letters and digits. Put a link to your verify page with this code on the certificate.
- The server sends only this data. The website draws the certificate.

### POST `/api/v1/certificates`

**Access:** Student

| Field | Type | Required | Validation |
|---|---|---|---|
| `course_id` | integer | Yes | Course that the student is enrolled in |

```json
{ "course_id": 1 }
```

**Response:** Certificate. Calling it again returns the same one.

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "code": "7KQ2M9XWPA4TRB6E",
    "student_name": "An Tran",
    "course_title": "Spring Boot",
    "instructor_name": "In Structor",
    "issued_at": "2026-12-23T15:20:50Z",
    "revoked": false
  }
}
```

**Errors:** `bad_request`, `course_not_enrolled`, `certificate_revoked`, `certificate_not_available` (the course has no quiz to grade), `certificate_not_ready` (the `message` has the number of unfinished items), `student_name_required` (send the student to their profile first)

### GET `/api/v1/certificates`

**Access:** Student

**Response:** list of the student's own Certificates, newest first, also revoked ones

```json
{
  "status": "200",
  "message": "success",
  "data": [
    {
      "code": "7KQ2M9XWPA4TRB6E",
      "student_name": "An Tran",
      "course_title": "Spring Boot",
      "instructor_name": "In Structor",
      "issued_at": "2026-12-23T15:20:50Z",
      "revoked": false
    }
  ]
}
```

### GET `/api/v1/certificates/{code}`

Lets anyone check a certificate. **Access:** Public

**Response:** Certificate, as above. Show clearly when `revoked` is `true`.

**Errors:** `certificate_not_found`

### PUT `/api/v1/admin/certificates/{code}/revoke`

Takes a certificate back. This cannot be undone. **Access:** Admin

| Field | Type | Required | Validation |
|---|---|---|---|
| `reason` | string | Yes | Not blank, max 255. Never shown to anyone else |

```json
{ "reason": "Issued by mistake" }
```

**Response:** No content. Repeating the call is safe.

```json
{ "status": "204", "message": "success", "data": null }
```

**Errors:** `bad_request`, `certificate_not_found`

---

## 25. Payouts

Instructors earn a [share](#26-admin-settings) of every sale of their courses. Courses owned by an admin earn nothing. An admin pays them by bank transfer outside the system, and then marks the month as paid here. All amounts are in VND.

A month is one in the time zone of the instructor. Endpoints under `/payouts` are for **Instructor** only, and those under `/admin/payouts` for **Admin**.

### GET `/api/v1/payouts/account`

**Response:** the bank account, or `data: null` when none is saved

```json
{
  "status": "200",
  "message": "success",
  "data": { "bank_name": "Vietcombank", "account_number": "0123456789", "account_name": "IN STRUCTOR" }
}
```

### PUT `/api/v1/payouts/account`

| Field | Type | Required | Validation |
|---|---|---|---|
| `bank_name` | string | Yes | Not blank, max 100 |
| `account_number` | string | Yes | 6 to 30 letters or digits, without spaces |
| `account_name` | string | Yes | Not blank, max 100 |
| `current_password` | string | Yes | Not blank |

```json
{
  "bank_name": "Vietcombank",
  "account_number": "0123456789",
  "account_name": "IN STRUCTOR",
  "current_password": "secret123"
}
```

**Response:** the saved account, as in `GET /payouts/account`

**Errors:** `bad_request`, `current_password_incorrect`, `too_many_requests`

### GET `/api/v1/payouts/balance`

**Response:** what the instructor has not been paid yet

```json
{ "status": "200", "message": "success", "data": { "unpaid_amount": 250000, "payable_amount": 100000 } }
```

`payable_amount` is the part of `unpaid_amount` from finished months. The rest is from the current month.

### GET `/api/v1/payouts/earnings`

**Query:** `pageNum`, `pageSize` (at most `50`)

**Response:** Page of earnings, newest first

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 10,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "course_title": "Spring Boot",
        "final_price": 200000,
        "instructor_percent": 50,
        "amount": 100000,
        "earned_at": "2026-11-23T15:20:50Z",
        "paid": false
      }
    ]
  }
}
```

`final_price` is what the student paid, and `amount` the share of the instructor, rounded down.

### GET `/api/v1/payouts`

**Query:** `pageNum`, `pageSize` (at most `50`)

**Response:** Page of the payouts to this instructor, newest first

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 10,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "month": "2026-11",
        "amount": 100000,
        "reference": "FT26335123456",
        "paid_at": "2026-12-02T03:00:00Z",
        "account_number": "0123456789"
      }
    ]
  }
}
```

### GET `/api/v1/admin/payouts/due`

Who has to be paid for a month.

| Query | Type | Required | Notes |
|---|---|---|---|
| `month` | string | Yes | `yyyy-MM`. A month that is over everywhere, so from 12:00 UTC on the 1st of the next month |
| `pageNum`, `pageSize` | integer | No | `pageSize` at most `50` |

**Response:** Page of instructors

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 10,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "instructor_id": 2,
        "full_name": "In Structor",
        "email": "instructor@example.com",
        "amount": 100000,
        "earning_count": 1,
        "account": { "bank_name": "Vietcombank", "account_number": "0123456789", "account_name": "IN STRUCTOR" }
      }
    ]
  }
}
```

- `amount` includes unpaid earnings from earlier months.
- `account` is `null` when the instructor saved none. They cannot be marked as paid yet.

**Errors:** `bad_request` (a missing or invalid `month`, or one that is not over)

### POST `/api/v1/admin/payouts`

Marks the money as paid. Call it after the bank transfer. It cannot be undone.

| Field | Type | Required | Validation |
|---|---|---|---|
| `instructor_id` | integer | Yes | |
| `month` | string | Yes | `yyyy-MM`, as in the list |
| `amount` | integer | Yes | The `amount` from the list |
| `reference` | string | Yes | Reference of the bank transfer. Not blank, max 100 |

```json
{ "instructor_id": 2, "month": "2026-11", "amount": 100000, "reference": "FT26335123456" }
```

**Response:** the payout

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "instructor_id": 2,
    "full_name": "In Structor",
    "email": "instructor@example.com",
    "month": "2026-11",
    "amount": 100000,
    "reference": "FT26335123456",
    "paid_at": "2026-12-02T03:00:00Z",
    "paid_by": 1,
    "account": { "bank_name": "Vietcombank", "account_number": "0123456789", "account_name": "IN STRUCTOR" }
  }
}
```

`paid_by` is the id of the admin.

**Errors:** `bad_request`, `user_not_found`, `payout_nothing_to_pay` (also when it was already marked), `payout_account_missing`, `payout_amount_changed` (load the list again)

### GET `/api/v1/admin/payouts`

**Query:** `pageNum`, `pageSize` (at most `50`)

**Response:** Page of all payouts, newest first. Each one has the fields of the response above. `account` is the one the money went to.

---

## 26. Admin settings

**Access** for every endpoint in this section: Admin. Instructors can also use the `GET` of [media storage](#get-put-apiv1adminsettingsmedia-storage).

Each group has a `GET` and a `PUT`. Both return the saved values in `data`. A `PUT` needs **every** field, and applies from the next request. Invalid or missing values return `bad_request`.

[Notifications](#get-put-apiv1adminsettingsnotifications) are a fourth group.

### GET, PUT `/api/v1/admin/settings/media-storage`

How much storage all videos, images and files may use together, and the largest video. **Access:** Instructor, Admin for `GET`. Admin for `PUT`.

| Field | Type | Default | Limits |
|---|---|---|---|
| `max_total_gb` | integer | `50` | Whole number, 1 to 10240 |
| `max_video_mb` | integer | `250` | Whole number, 1 to 5120, and not more than `max_total_gb` (1 GB is 1024 MB) |

```json
{ "max_total_gb": 50, "max_video_mb": 250 }
```

**Response `data`:** the limits and the storage in use

```json
{ "max_total_gb": 50, "max_video_mb": 250, "used_bytes": 13314398617 }
```

- `used_bytes` includes unfinished uploads and unused files until they are deleted. It leaves out images and files from before this limit existed.
- `max_total_gb` can be below the storage in use. Nothing is deleted because of it, but new uploads return `media_storage_full`.

### GET, PUT `/api/v1/admin/settings/password-policy`

Requirements for new passwords. Existing passwords keep working.

| Field | Type | Default | Limits |
|---|---|---|---|
| `enabled` | boolean | `true` | When `false`, only the limits of 8 characters and 72 bytes apply |
| `min_length` | integer | `8` | 8 to `max_length` |
| `max_length` | integer | `64` | `min_length` to 72 |
| `require_uppercase`, `require_lowercase`, `require_number`, `require_special` | boolean | `false` | |

```json
{
  "enabled": true,
  "min_length": 8,
  "max_length": 64,
  "require_uppercase": false,
  "require_lowercase": false,
  "require_number": false,
  "require_special": false
}
```

Forms for a new password use the public [`GET /auth/password-policy`](#get-apiv1authpassword-policy) instead.

### GET, PUT `/api/v1/admin/settings/account-lockout`

When failed logins lock an email.

| Field | Type | Default | Limits |
|---|---|---|---|
| `enabled` | boolean | `true` | When `false`, a login is limited to 10 per email per 15 minutes, with `too_many_requests` |
| `threshold` | integer | `10` | Failures until the lock, 5 to 20 |
| `lockout_minutes` | integer | `15` | How long it is locked, 1 to 1440 |
| `reset_after_minutes` | integer | `15` | Minutes without a failure until the count starts again, 1 to `lockout_minutes` |

```json
{ "enabled": true, "threshold": 10, "lockout_minutes": 15, "reset_after_minutes": 15 }
```

A lock only stops logins with a password. It ends after a password reset by email, or when an admin [removes it](#delete-apiv1adminstudentsidlogin-lock).

### GET, PUT `/api/v1/admin/settings/revenue-share`

The share of a sale that the instructor gets.

| Field | Type | Default | Limits |
|---|---|---|---|
| `instructor_percent` | integer | `50` | Whole number, 0 to 100 |

```json
{ "instructor_percent": 50 }
```

A change applies only to orders that succeed after it.
