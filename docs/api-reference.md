# API Reference

Complete catalog of all **35 controllers** (**144 REST endpoints**, including 3 raw binary endpoints, plus STOMP WebSocket destinations) organized by Spring Modulith module.

- All JSON responses follow the `ApiResponse<T>` envelope and global `snake_case` naming described in [README.md](./README.md).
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

### `UserProfileCompositionController` (`composition`) — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/users/{id}` | Admin / Public per rule | Public instructor profile enriched with courses |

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
| `DELETE` | `/api/v1/admin/category/{id}` | Admin | Delete category (fails if children/courses/topics exist) |

### `TopicController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/topics/{id}` | Public | Get topic by ID |
| `GET` | `/api/v1/topics/category/{id}` | Public | List topics for a category |
| `GET` | `/api/v1/admin/topics/paging` | Admin | Paginated topics |
| `POST` | `/api/v1/admin/topics` | Admin | Create topic |
| `PUT` | `/api/v1/admin/topics/{id}` | Admin | Update topic |
| `DELETE` | `/api/v1/admin/topics/{id}` | Admin | Delete topic |

### `CourseController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/courses/spec` | Public | Specification-based dynamic course search |
| `GET` | `/api/v1/courses/category/{categoryName}` | Public | Courses by category |
| `GET` | `/api/v1/courses/search` | Public | Multi-filter paginated course search |
| `GET` | `/api/v1/courses/suggestions` | Public | Search title autocomplete suggestions |
| `GET` | `/api/v1/courses/{id}` | Public | Course details by ID |
| `GET` | `/api/v1/courses/{slug}/learn` | Public | Course learning view by slug |
| `GET` | `/api/v1/admin/courses/paging` | Instructor / Admin | Paginated admin course list |
| `POST` | `/api/v1/admin/courses` | Instructor / Admin | Create course |
| `PUT` | `/api/v1/admin/courses/{id}` | Instructor / Admin | Update course |
| `PUT` | `/api/v1/admin/courses/{id}/status` | Admin | Approve/reject course status |
| `DELETE` | `/api/v1/admin/courses/{id}` | Instructor / Admin | Delete course (fails if sections exist) |
| `GET` | `/api/v1/admin/courses/promotions/{promotionId}` | Instructor / Admin | List courses eligible for promotion assignment |

### `SectionController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/admin/sections` | Instructor / Admin | Create section |
| `GET` | `/api/v1/admin/sections/{id}` | Instructor / Admin | Get section with curriculum items |
| `PUT` | `/api/v1/admin/sections/{id}` | Instructor / Admin | Update section |
| `DELETE` | `/api/v1/admin/sections/{id}` | Instructor / Admin | Delete section |

### `LectureController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/admin/lectures` | Instructor / Admin | Create lecture |
| `PUT` | `/api/v1/admin/lectures/{id}` | Instructor / Admin | Update lecture |
| `DELETE` | `/api/v1/admin/lectures/{id}` | Instructor / Admin | Delete lecture |

### `QuizController` & `QuestionController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/admin/quizzes` | Instructor / Admin | Create quiz |
| `PUT` | `/api/v1/admin/quizzes/{id}` | Instructor / Admin | Update quiz |
| `DELETE` | `/api/v1/admin/quizzes/{id}` | Instructor / Admin | Delete quiz |
| `POST` | `/api/v1/admin/questions` | Instructor / Admin | Create question with answers |
| `PUT` | `/api/v1/admin/questions/{id}` | Instructor / Admin | Update question |
| `GET` | `/api/v1/admin/questions/{id}` | Instructor / Admin | Get question details |

---

## 3. Commerce & Orders (`order`)

### `CartController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/carts/add-to-cart/course/{courseId}` | Student | Add course to cart |
| `GET` | `/api/v1/carts` | Student | List student cart items |
| `PUT` | `/api/v1/carts/{cartId}` | Student | Toggle `buy_later` status |
| `DELETE` | `/api/v1/carts/{cartId}` | Student | Remove item from cart |

### `CouponController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/coupons/code/{code}` | Public | Validate & fetch coupon by code |
| `GET` | `/api/v1/admin/coupons/paging` | Admin | Paginated coupons |
| `POST` | `/api/v1/admin/coupons` | Admin | Create coupon |
| `PUT` | `/api/v1/admin/coupons/{couponId}` | Admin | Update coupon |
| `DELETE` | `/api/v1/admin/coupons/{id}` | Admin | Delete coupon |

### `PromotionController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/admin/promotions/paging` | Admin | Paginated promotions |
| `POST` | `/api/v1/admin/promotions` | Admin | Create promotion |
| `PUT` | `/api/v1/admin/promotions/{promotionId}` | Admin | Update promotion |
| `DELETE` | `/api/v1/admin/promotions/{promotionId}` | Admin | Delete promotion |
| `POST` | `/api/v1/admin/add/course/{courseId}/to/promotion/{promotionId}` | Admin | Assign course to promotion |
| `DELETE` | `/api/v1/admin/remove/course/{courseId}/from/promotion/{promotionId}` | Admin | Remove course from promotion |

### `OrderController` — `/api/v1`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/orders` | Student | Create pending order |
| `PUT` | `/api/v1/orders/{orderId}/status` | Student | Update order status |
| `GET` | `/api/v1/orders/user` | Student | List current student's orders |
| `GET` | `/api/v1/orders/user/status/{status}` | Student | Filter student orders by status |
| `GET` | `/api/v1/orders/beseller-courses` | Public | Top best-selling courses |
| `GET` | `/api/v1/admin/orders/paging` | Admin | Paginated admin order list |

---

## 4. Payments (`payment`)

### `PaymentController` — `/api/v1/payments`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/v1/payments/vn-pay` | Student | Create signed VNPay checkout URL |
| `GET` | `/api/v1/payments/vn-pay-callback` | Student | Handle VNPay callback (`vnp_ResponseCode`) |
| `POST` | `/api/v1/payments/vn-pay-success` | Student | Persist payment & publish `PaymentCompletedEvent` |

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
| `POST` | `/api/v1/reviews` | Public / Student | Create review |
| `PUT` | `/api/v1/reviews/{id}` | Public / Student | Update review |
| `GET` | `/api/v1/reviews/search/{courseId}` | Public | Paginated reviews + star breakdown |
| `GET` | `/api/v1/admin/reviews/paging` | Admin | Paginated admin review moderation list |
| `PUT` | `/api/v1/admin/reviews/{id}/status` | Admin | Moderate review status |

---

## 7. Virtual Classroom (`classroom`)

| Controller | Method & Path | Description |
|---|---|---|
| `ClassroomController` | `POST /api/v1/classrooms`, `PUT /api/v1/classrooms/{classroomId}`, `GET /api/v1/classrooms/course/{courseId}`, `GET /api/v1/classrooms/{classroomId}` | Manage classrooms per course |
| `MeetingController` | `POST /api/v1/meetings`, `PUT /api/v1/meetings/{meetingId}`, `DELETE /api/v1/meetings/{meetingId}` | Schedule live meetings |
| `ReferenceController` | `POST /api/v1/references`, `PUT /api/v1/references/{referenceId}`, `DELETE /api/v1/references/{referenceId}` | Manage reference groups |
| `ReferenceFileController` | `POST /api/v1/referencefiles`, `DELETE /api/v1/referencefiles/{id}` | Attach/delete reference files |
| `ExerciseController` | `POST /api/v1/exercises`, `PUT /api/v1/exercises/{exerciseId}`, `GET /api/v1/exercises/{exerciseId}`, `DELETE /api/v1/exercises/{exerciseId}` | Manage exercises & deadlines |
| `ExerciseFileController` | `POST /api/v1/exercise-files`, `PUT /api/v1/exercise-files/{id}`, `DELETE /api/v1/exercise-files/{id}` | Manage exercise attachments |
| `StudentExerciseController` | `POST /api/v1/student-exercises`, `PUT /api/v1/student-exercises/{id}`, `DELETE /api/v1/student-exercises/{id}`, `GET /api/v1/student-exercises/exercise/{exerciseId}`, `GET /api/v1/student-exercises/exercise/{exerciseId}/list` | Student submissions & grading list |
| `ReviewClassroomController` | `POST /api/v1/review-classrooms`, `PUT /api/v1/review-classrooms/{id}`, `GET /api/v1/review-classrooms/classroom/{classroomId}`, `GET /api/v1/review-classrooms/student` | Classroom reviews |

---

## 8. Discussion & WebSocket (`discussion`)

| Controller | Method & Path | Description |
|---|---|---|
| `QuestionLectureController` | `POST /api/v1/question-lecture`, `PUT /api/v1/question-lecture/{id}`, `DELETE /api/v1/question-lecture/{id}`, `GET /api/v1/question-lecture/lectures/{lectureId}`, `GET /api/v1/question-lecture/course/{courseId}`, `GET /api/v1/question-lecture/section/{sectionId}` | Lecture Q&A threads |
| `StudentAnswerController` | `POST /api/v1/student-answer`, `PUT /api/v1/student-answer/{id}`, `DELETE /api/v1/student-answer/{id}` | Student replies |
| `UserAnswerController` | `POST /api/v1/user-answer`, `PUT /api/v1/user-answer/{id}`, `DELETE /api/v1/user-answer/{id}` | Instructor/admin replies |
| `MessageController` | STOMP `SEND /app/chat/{questionId}` → `SUBSCRIBE /topic/questions/{questionId}` | Real-time Q&A broadcast |
| `CommentController` | *(commented-out legacy STOMP mappings)* | Reserved placeholder |

---

## 9. Analytics (`analytics`)

### `StatisticController` — `/api/v1`
| Method | Path | Response Type | Description |
|---|---|---|---|
| `GET` | `/api/v1/statistic/dashboard` | `ApiResponse<Dashboard>` | Role-scoped totals (orders, reviews, courses, students) |
| `GET` | `/api/v1/statistic/time` | `ApiResponse<List<StatisticTime>>` | Revenue series by `year` or `month`+`year` |
| `GET` | `/api/v1/statistic/course` | `ApiResponse<List<StatisticCourse>>` | Course revenue breakdown for date range |
| `POST` | `/api/v1/statistic/time/export` | `byte[]` (`.xlsx`) | Export time revenue report to Excel |
| `POST` | `/api/v1/statistic/course/export` | `byte[]` (`.xlsx`) | Export course revenue report to Excel |

---

## 10. Media (`media`)

### `MediaController` — `/api/v1/medias`
| Method | Path | Response Type | Description |
|---|---|---|---|
| `POST` | `/api/v1/medias` | `ApiResponse<Media>` | Upload file (returns `duration` for videos) |
| `PUT` | `/api/v1/medias/{id}` | `ApiResponse<Media>` | Replace existing media asset |
| `GET` | `/api/v1/medias/{id}` | `ApiResponse<String>` | Get Cloudinary delivery URL |
| `DELETE` | `/api/v1/medias/{id}` | `ApiResponse<Void>` | Delete media asset |
| `GET` | `/api/v1/medias/download` | `byte[]` (`octet-stream`) | Stream binary download by `fileUrl` & `fileName` |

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
      "course_id": 1,
      "price": 199000
    }
  ]
}
```

### VNPay Payment Success Notification
```json
// POST /api/v1/payments/vn-pay-success
{
  "amount": 15920000,
  "bank_code": "NCB",
  "bank_tran_no": "VNP14258963",
  "card_type": "ATM",
  "pay_date": "20261220213000",
  "order_id": 42
}
```
