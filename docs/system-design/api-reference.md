# API Reference

Complete catalog of all **28 controllers** (**117 REST endpoints**, including 3 raw binary endpoints, plus STOMP WebSocket destinations) organized by Spring Modulith module.

- All JSON responses follow the `ApiResponse<T>` envelope and global `snake_case` naming described in [README.md](../README.md).
- Interactive OpenAPI UI is served at `/swagger-ui.html` (spec at `/v3/api-docs`).

---

## 1. Identity (`identity`)

### `AuthenticationController` — `/api/v1/auth`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/auth/login` | Public | Authenticate user or student and issue JWT |
| `POST` | `/api/v1/auth/register` | Public | Register new student and send email OTP |
| `POST` | `/api/v1/auth/verify` | Public | Verify student account using OTP code |
| `POST` | `/api/v1/auth/resend` | Public | Resend verification OTP email |
| `POST` | `/api/v1/auth/outbound/authentication` | Public | Google OAuth2 web code exchange login |
| `POST` | `/api/v1/auth/outbound/authentication/mobile` | Public | Google OAuth2 mobile user login |
| `POST` | `/api/v1/auth/forgotpassword` | Public | Send password recovery email |
| `PUT` | `/api/v1/auth/password` | Public | Update password |

### `UserController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/admin/users/{id}` | Admin | Get user details by ID |
| `GET` | `/api/v1/admin/users/paging` | Admin | Paginated user list (`pageNum`, `pageSize`, `keyword`) |
| `POST` | `/api/v1/admin/users` | Admin | Create user |
| `PUT` | `/api/v1/admin/users/{id}` | Admin | Update user |
| `DELETE` | `/api/v1/admin/users/{id}` | Admin | Delete user |
| `PUT` | `/api/v1/admin/users/{id}/status/{status}` | Admin | Toggle active status |

### `StudentController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/admin/students/paging` | Admin | Paginated student list |
| `PUT` | `/api/v1/admin/students/{id}/status/{status}` | Admin | Toggle student active status |
| `PUT` | `/api/v1/students/profile` | Authenticated | Update student profile |

---

## 2. Course Catalog (`course`)

### `CategoryController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/category/{id}` | Public | Get category by ID |
| `GET` | `/api/v1/category/name/{name}` | Public | Get category by name |
| `GET` | `/api/v1/category/parents` | Public | List root parent categories |
| `GET` | `/api/v1/admin/category/paging` | Admin | Paginated categories |
| `POST` | `/api/v1/admin/category` | Admin | Create category |
| `PUT` | `/api/v1/admin/category/{id}` | Admin | Update category |
| `DELETE` | `/api/v1/admin/category/{id}` | Admin | Delete category (fails if children or courses exist) |

### `CourseController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/courses/category/{categoryName}` | Public | Courses on sale by category |
| `GET` | `/api/v1/courses/search` | Public | Paginated search of courses on sale by `keyword`, `level`, `free`, `ratingStar` and `categoryName` |
| `GET` | `/api/v1/courses/suggestions` | Public | Title suggestions from courses on sale |
| `GET` | `/api/v1/courses/{id}` | Public | Outline of a course on sale |
| `GET` | `/api/v1/courses/{slug}/learn` | Public | Course learning view by slug |
| `GET` | `/api/v1/admin/courses/paging` | Instructor / Admin | Paginated admin course list. `editedSinceReview=true` lists courses on sale edited since the last review |
| `POST` | `/api/v1/admin/courses` | Instructor / Admin | Create course |
| `PUT` | `/api/v1/admin/courses/{id}` | Instructor / Admin | Update course |
| `GET` | `/api/v1/admin/courses/{id}` | Instructor / Admin | Full course with its review details |
| `POST` | `/api/v1/admin/courses/{id}/submit` | Instructor / Admin | Submit a course for review |
| `POST` | `/api/v1/admin/courses/{id}/unpublish` | Owner | Cancel a submission or stop selling |
| `PUT` | `/api/v1/admin/courses/{id}/status` | Admin | Approve, refuse, recheck or take down a course |
| `DELETE` | `/api/v1/admin/courses/{id}` | Instructor / Admin | Delete course (fails if it has sections, students, orders, carts or a promotion) |

### `UserProfileController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/users/{id}` | Admin / Public per rule | Public instructor profile enriched with courses |

### `SectionController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/admin/sections` | Instructor / Admin | Create section |
| `GET` | `/api/v1/admin/sections/{id}` | Instructor / Admin | Get section with curriculum items |
| `PUT` | `/api/v1/admin/sections/{id}` | Instructor / Admin | Update section |
| `DELETE` | `/api/v1/admin/sections/{id}` | Instructor / Admin | Delete section (fails if it has lectures or quizzes) |

### `LectureController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/admin/lectures` | Instructor / Admin | Create lecture |
| `PUT` | `/api/v1/admin/lectures/{id}` | Instructor / Admin | Update lecture |
| `DELETE` | `/api/v1/admin/lectures/{id}` | Instructor / Admin | Delete lecture, keeping the students' data (fails for the last video of a course on sale) |
| `GET` | `/api/v1/lectures/{id}/video` | Enrolled student / Course owner / Admin | Get a link for watching the video, valid for 4 hours |

### `QuizController` & `QuestionController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/admin/quizzes` | Instructor / Admin | Create quiz |
| `PUT` | `/api/v1/admin/quizzes/{id}` | Instructor / Admin | Update quiz |
| `DELETE` | `/api/v1/admin/quizzes/{id}` | Instructor / Admin | Delete quiz with its questions, keeping the students' data |
| `POST` | `/api/v1/admin/questions` | Instructor / Admin | Create question with its `type` and answers |
| `PUT` | `/api/v1/admin/questions/{id}` | Instructor / Admin | Update question |
| `GET` | `/api/v1/admin/questions/{id}` | Instructor / Admin | Get question details |
| `DELETE` | `/api/v1/admin/questions/{id}` | Instructor / Admin | Delete question with its answers |
| `DELETE` | `/api/v1/admin/questions/{questionId}/answers/{answerId}` | Instructor / Admin | Delete answer (fails if the remaining answers do not fit the type) |

---

## 3. Commerce & Orders (`order`)

### `CartController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/carts/add-to-cart/course/{courseId}` | Student | Add course to cart. Adding it again returns the same item |
| `GET` | `/api/v1/carts` | Student | List cart items with their `availability` |
| `PUT` | `/api/v1/carts/{cartId}` | Student | Toggle `buy_later` status |
| `DELETE` | `/api/v1/carts/{cartId}` | Student | Remove item from cart |

### `CouponController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/coupons/code/{code}` | Public | Check a coupon by code, ignoring case |
| `GET` | `/api/v1/admin/coupons/paging` | Admin | Paginated coupons with `max_uses` and `used_count` |
| `POST` | `/api/v1/admin/coupons` | Admin | Create coupon |
| `PUT` | `/api/v1/admin/coupons/{couponId}` | Admin | Update coupon |
| `DELETE` | `/api/v1/admin/coupons/{id}` | Admin | Delete a coupon without orders |

### `PromotionController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/admin/promotions/paging` | Admin | Paginated promotions |
| `POST` | `/api/v1/admin/promotions` | Admin | Create promotion |
| `PUT` | `/api/v1/admin/promotions/{promotionId}` | Admin | Update promotion |
| `DELETE` | `/api/v1/admin/promotions/{promotionId}` | Admin | Delete a promotion without courses |
| `POST` | `/api/v1/admin/add/course/{courseId}/to/promotion/{promotionId}` | Admin | Assign course to promotion |
| `DELETE` | `/api/v1/admin/remove/course/{courseId}/from/promotion/{promotionId}` | Admin | Remove course from promotion |
| `GET` | `/api/v1/admin/courses/promotions/{promotionId}` | Admin | Courses of a promotion, and those that can be added to it |

### `OrderController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/orders` | Student | Create an order. A total of 0 completes at once, anything else has to be paid within 15 minutes |
| `GET` | `/api/v1/orders/{orderId}/status` | Student | `status` and `failure_code` of an own order |
| `GET` | `/api/v1/orders/user` | Student | List current student's orders |
| `GET` | `/api/v1/orders/user/status/{status}` | Student | Filter student orders by status |
| `GET` | `/api/v1/orders/beseller-courses` | Public | Best-selling courses, by number of sales |
| `GET` | `/api/v1/admin/orders/paging` | Admin | Paginated admin order list with `reason_failed` |
| `PUT` | `/api/v1/admin/orders/{orderId}/status` | Admin | Cancel a `PENDING` order, with a `reason` |

---

## 4. Payments (`payment`)

### `PaymentController` — `/api/v1/payments`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/payments/vn-pay` | Student | Create signed VNPay checkout URL. It expires with the order |
| `GET` | `/api/v1/payments/vn-pay-callback` | Student | Verify the VNPay result, complete the payment & publish `PaymentCompletedEvent` |
| `GET` | `/api/v1/payments/vn-pay-ipn` | VNPay | Result from VNPay's servers, in VNPay's own response format |
| `POST` | `/api/v1/payments/sepay` | Student | QR code and details for a bank transfer |

### `SePayWebhookController` — `/api/v1/payments/sepay-webhook`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/payments/sepay-webhook` | SePay (`Authorization: Apikey <key>`) | Save a bank transfer. Answers `{"success": true}`, or HTTP 400, 401 or 500 with `{"success": false}` |

### `PaymentReviewController`, `PaymentTransactionController`, `RefundController` — `/api/v1/admin/payments`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/admin/payments/reviews` | Admin | Payments that need a decision, oldest first |
| `PUT` | `/api/v1/admin/payments/{paymentId}/review` | Admin | `ACCEPT` or `CLOSE` a payment |
| `GET` | `/api/v1/admin/payments/transactions` | Admin | Money that could not be used for an order, oldest first |
| `PUT` | `/api/v1/admin/payments/transactions/{transactionId}` | Admin | `ASSIGN` the money to an order, or `CLOSE` it |
| `GET` | `/api/v1/admin/payments/refunds` | Admin | Payments with money to pay back |
| `PUT` | `/api/v1/admin/payments/{paymentId}/refunded` | Admin | Mark the money as paid back |

---

## 5. Learning & Notes (`learning`)

### `LearningCourseController`, `LearningLectureController`, `LearningQuizController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/learning-course/student` | Student | List enrolled courses with progress % |
| `POST` | `/api/v1/learning-course` | Student | Manually enroll in a course |
| `POST` | `/api/v1/learning-lectures` | Student | Record lecture progress (`watching_second`, `finished`) |
| `POST` | `/api/v1/learning-quizzes` | Student | Record quiz completion (`finished`) |

### `NoteController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/notes/section/{sectionId}` | Student | List notes in a section |
| `GET` | `/api/v1/notes/course/{courseId}` | Student | List notes in a course |
| `POST` | `/api/v1/notes` | Student | Create timestamped note |
| `PUT` | `/api/v1/notes` | Student | Update note |
| `DELETE` | `/api/v1/notes/{id}` | Student | Delete note |

---

## 6. Reviews (`review`)

### `ReviewController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/reviews` | Public / Student | Create review, one per student and course |
| `PUT` | `/api/v1/reviews/{id}` | Public / Student | Update review. An approved one waits for approval again |
| `GET` | `/api/v1/reviews/search/{courseId}` | Public | Paginated approved reviews + star breakdown |
| `GET` | `/api/v1/admin/reviews/paging` | Admin | Paginated review moderation list with the refusal `reason`, last updated first |
| `PUT` | `/api/v1/admin/reviews/{id}/status` | Admin | Moderate review status. A refusal needs a `reason` |

---

## 7. Discussion & WebSocket (`discussion`)

| Controller | Method & Path | Description |
|---|---|---|
| `QuestionLectureController` | `POST /api/v1/question-lecture`, `PUT /api/v1/question-lecture/{id}`, `DELETE /api/v1/question-lecture/{id}`, `GET /api/v1/question-lecture/{id}`, `GET /api/v1/question-lecture/lectures/{lectureId}`, `GET /api/v1/question-lecture/course/{courseId}`, `GET /api/v1/question-lecture/section/{sectionId}` | Lecture Q&A threads. The three lists are paged, newest question first. At most 10 new questions per student and hour |
| `StudentAnswerController` | `POST /api/v1/student-answer`, `PUT /api/v1/student-answer/{id}`, `DELETE /api/v1/student-answer/{id}` | Student replies, at most 30 new ones per student and hour |
| `UserAnswerController` | `POST /api/v1/user-answer`, `PUT /api/v1/user-answer/{id}`, `DELETE /api/v1/user-answer/{id}` | Instructor/admin replies |
| *(none, sent by the server)* | STOMP `SUBSCRIBE /topic/questions/{questionId}` | New answers in realtime. Needs a token and access to the course |
| `CommentController` | *(commented-out legacy STOMP mappings)* | Reserved placeholder |

---

## 8. Analytics (`analytics`)

### `StatisticController` — `/api/v1`
| Method | Path | Response Type | Description |
|---|---|---|---|
| `GET` | `/api/v1/statistic/dashboard` | `ApiResponse<Dashboard>` | Role-scoped totals: orders with a sale, approved reviews, courses, students |
| `GET` | `/api/v1/statistic/time` | `ApiResponse<List<StatisticTime>>` | Revenue in VND per month of a `year`, or per day of a `month` |
| `GET` | `/api/v1/statistic/course` | `ApiResponse<List<StatisticCourse>>` | Sales and revenue per course, `from` to `to` |
| `GET` | `/api/v1/statistic/time/export` | `byte[]` (`.xlsx`) | The same numbers and parameters as `/statistic/time` |
| `GET` | `/api/v1/statistic/course/export` | `byte[]` (`.xlsx`) | The same numbers and parameters as `/statistic/course` |

---

## Notifications (`notification`)

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/notifications` | Logged in | Own notifications, newest first (`pageNum`, `pageSize`, `unread`) |
| `GET` | `/api/v1/notifications/unread-count` | Logged in | Number of unread notifications |
| `PUT` | `/api/v1/notifications/{id}/read` | Logged in | Mark one as read |
| `PUT` | `/api/v1/notifications/read` | Logged in | Mark all as read |
| `GET` | `/api/v1/admin/settings/notifications` | Admin | Email and realtime switches of each type |
| `PUT` | `/api/v1/admin/settings/notifications` | Admin | Change all switches |
| STOMP `SUBSCRIBE` | `/user/queue/notifications` | Logged in | Own new notifications in realtime |

---

## 9. Media (`media`)

### `MediaController` — `/api/v1/medias`
| Method | Path | Response Type | Description |
|---|---|---|---|
| `POST` | `/api/v1/medias` | `ApiResponse<Media>` | Upload an image or a file (students: images only) |
| `POST` | `/api/v1/medias/presigned-upload` | `ApiResponse<PresignedUploadVM>` | Get a link for uploading an image or a file straight to S3 |
| `GET` | `/api/v1/medias/{id}` | `ApiResponse<String>` | Get the public URL |
| `DELETE` | `/api/v1/medias/{id}` | `ApiResponse<Void>` | Delete an image or a file |
| `GET` | `/api/v1/medias/download` | `byte[]` (`octet-stream`) | Stream binary download by `fileUrl` & `fileName` (images and files only) |

### `VideoController` — `/api/v1/admin/videos` (Instructor / Admin)
| Method | Path | Response Type | Description |
|---|---|---|---|
| `POST` | `/api/v1/admin/videos` | `ApiResponse<VideoUploadVM>` | Get a link for uploading a lecture video straight to S3 |
| `POST` | `/api/v1/admin/videos/{id}/complete` | `ApiResponse<VideoVM>` | Report a finished upload, so that a lecture can use the video |

### `MediaStorageSettingsController` — `/api/v1/admin/settings/media-storage` (`GET`: Instructor / Admin, `PUT`: Admin)
| Method | Path | Response Type | Description |
|---|---|---|---|
| `GET` | `/api/v1/admin/settings/media-storage` | `ApiResponse<MediaStorageVM>` | Get the storage in use, the total limit and the largest video |
| `PUT` | `/api/v1/admin/settings/media-storage` | `ApiResponse<MediaStorageVM>` | Change both limits |

---

## Representative `snake_case` Payloads

### Login Request & Response
```json
// POST /api/v1/auth/login
{
  "email": "student@example.com",
  "password": "secret"
}
```

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "user": {
      "id": 12,
      "email": "student@example.com",
      "first_name": "John",
      "last_name": "Doe",
      "role": "ROLE_STUDENT"
    }
  }
}
```

### Create Order Request
```json
// POST /api/v1/orders
{
  "coupon_code": "SAVE20",
  "order_details": [
    {
      "course_id": 1
    }
  ]
}
```

### Order in a Response
```json
// GET /api/v1/orders/user
{
  "id": "01a2b656-d650-7c44-9d0a-3f6b2e81c7d5",
  "coupon": "SALE10",
  "status": "PENDING",
  "failure_code": null,
  "order_details": [
    { "id": 40, "price": 200000, "final_price": 126000 },
    { "id": 41, "price": 300000, "final_price": 270000 }
  ],
  "total_price": 396000
}
```
Orders and payments have UUIDs, everything else has numbers. Other fields are left out. The first course is in a 30% promotion, and the coupon takes off another 10%.

### Create Coupon Request
```json
// POST /api/v1/admin/coupons
{
  "code": "SALE10",
  "discount_percent": 10,
  "max_uses": 100,
  "start_time": "2027-01-01 00:00:00",
  "end_time": "2027-02-01 00:00:00"
}
```
