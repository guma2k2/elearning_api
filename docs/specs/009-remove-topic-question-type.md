# 009: Remove topics, add a question type, and publish courses safely

**Status:** Approved on 2026-12-26. Spec 010 was approved separately on the same day and then merged into this one. Later that day it was checked against the code, which added rules 48 to 52 and changed rules 2, 8, 38, 43 and 45.
**Modules:** `course`, `order`, `learning`, `discussion`, with access rules and error codes in `common`

The spec has three parts:

- **A. Topics:** remove the `topic` table and everything that uses it.
- **B. Question type:** tell radio questions from checkbox questions.
- **C. Publishing:** fix three problems. Paid courses can be taken for free, unpublished courses are visible to everyone, and instructors cannot submit a course for review.

Implement them in the order A, C, B. A and C change the same course code and search query. B uses the shared edit check that C adds.

| API | Endpoint | Who | Change |
|---|---|---|---|
| The 6 topic APIs | `/api/v1/topics/**`, `/api/v1/admin/topics/**` | As today | Removed |
| Search by any field | `GET /api/v1/courses/spec` | Everyone | Removed |
| Submit for review (new) | `POST /api/v1/admin/courses/{id}/submit` | Course owner, admins | Moves the course to `UNDER_REVIEW` |
| Withdraw (new) | `POST /api/v1/admin/courses/{id}/unpublish` | Course owner | Cancels a submission or stops selling |
| Approve, refuse, take down | `PUT /api/v1/admin/courses/{id}/status` | Admins | Only valid steps are allowed. Approving and rechecking also send `content_updated_at` |
| Create, update a course | `POST /api/v1/admin/courses`, `PUT /api/v1/admin/courses/{id}` | As today | `topic_id` leaves the request. Saves the right price, validates the data, and an edit no longer removes `PUBLISHED` |
| Create, update a question | `POST /api/v1/admin/questions`, `PUT /api/v1/admin/questions/{id}` | As today | `type` is added, the number of correct answers is checked, and refused while the course is under review |
| Create, update, delete a section, lecture or quiz | `/api/v1/admin/sections`, `lectures`, `quizzes` | As today | Refused while the course is under review. A lecture or quiz that students have used cannot be deleted |
| Delete a course | `DELETE /api/v1/admin/courses/{id}` | As today | Refused while the course is under review, or when it has students, orders or cart items |
| Staff course list | `GET /api/v1/admin/courses/paging` | As today | New filter `editedSinceReview` |
| Search | `GET /api/v1/courses/search` | Everyone | The `topicId` filter is removed. Only `PUBLISHED` courses |
| By category, suggestions, detail | `GET /api/v1/courses/category/{categoryName}`, `/suggestions`, `/{id}` | Everyone | Only `PUBLISHED` courses |
| Best sellers | `GET /api/v1/orders/beseller-courses` | Everyone | Only `PUBLISHED` courses |
| Add to cart, order, join a free course | `POST /api/v1/carts/add-to-cart/course/{courseId}`, `POST /api/v1/orders`, `POST /api/v1/learning-course` | Students | Only `PUBLISHED` courses are accepted |
| Delete a category | `DELETE /api/v1/admin/category/{id}` | Admins | No longer returns `category_has_topics` |
| Every API that returns full courses | For example `GET /api/v1/courses/{id}` | As today | `topic_id` is removed, `breadcrumb` gets shorter |
| Every API that returns questions | For example `GET /api/v1/courses/{slug}/learn` | As today | `type` is added |

## Context

### A. Topics

- Each course has one category and one topic. Topics and categories are linked many-to-many through `category_topic`.
- Topics are used for three things: a filter in the course search, the last part of `breadcrumb`, and refusing to delete a category that has topics.
- Every query that loads courses joins the topic, so a course without one does not appear anywhere.

### B. Question type

- `question` only has `title` and `quiz_id`. Each answer has a `correct` field.
- The server does not check the number of correct answers. A question can have no correct answer, or no answers at all.
- When a question is updated, **a newly added answer is always saved as wrong**, even if the request sends `correct: true`. Spec 003 lists this as a known risk.
- There is no API to delete an answer. Answers left out of an update are kept.
- The client checks the quiz. The server only stores `finished`.

### C. Submitting, publishing and selling

- **The price is ignored on create.** A new course is always saved as free, even when the request sends `free: false` and a price. Students can join it at once, and keep access after the course gets a price.
- **The price is not validated.** A negative price is saved. So is a paid course without a price, and ordering that course returns `internal_error`.
- **The public APIs do not filter by status.** Anyone can see courses that were never approved. The course detail also returns the admin's reason for refusing the course, and the learning screen returns it to students.
- **The cart, orders and free enrollment do not check the status.**
- **Only admins can change the status,** and from any status to any other. Instructors have no way to submit a course.
- **Updating a course always sets it to `UNPUBLISHED`,** but changing a lecture or quiz does not.
- **An old refusal reason is not cleared** when the course is approved.
- **Deleting content that students have used returns `internal_error`,** because progress, notes and questions still point to the lecture or quiz. The same happens to a course without sections that is in a cart, an order or a student's course list.

## Decisions

### A. Topics

- The `topic` table is removed.
- Topic data is deleted, not turned into categories.

### B. Question type

- `question` gets a field that tells one correct answer (radio) from several (checkbox).
- A checkbox question needs at least 2 correct answers.
- A question without a correct answer cannot be saved.

### C. Submitting, publishing and selling

- When an instructor edits a course that is on sale, the change applies right away and the course stays `PUBLISHED`. An admin reviews it afterwards and takes it down if there is a problem.
- The course owner can cancel a submission and stop selling a course.
- Nobody can edit a course while it is under review.
- Submitting needs an image, a description, a valid price and at least one lecture with a video.
- Admins get a filter for courses edited since the last approval or recheck.
- That filter lists only courses on sale.
- An admin cannot approve or recheck a version they have not seen. If the course was edited after they loaded it, the request is refused.
- Content that students have used cannot be deleted. The instructor gets a clear error, and the students' data is kept.
- The API does not support old requests from the website. The website is updated when the API is ready.

## Terms

- **Owner:** the staff user who created the course (`course.user`).
- **Content:** the course's own fields, and its sections, lectures, quizzes, questions and answers.
- **Public APIs:** the course APIs that need no login.
- **Enrolled:** the student has a `learning_course` record for the course.

## Do

- Remove the `topic` table, the `category_topic` join table, the `course.topic_id` column and all topic code.
- Add `type` to questions, and return it wherever questions are returned.
- Check the number of correct answers against `type` when a question is created or updated.
- Save newly added answers with the `correct` value that was sent. Without this fix, a correct answer cannot be added to an existing checkbox question.
- Let the owner submit a course, cancel the submission and stop selling.
- Allow only the status changes in the table of rule 20.
- Keep `PUBLISHED` when a course on sale is edited, and let admins filter the courses edited since the last review.
- Save `free` and `price` correctly on create, and validate them on create and update.
- Show and sell only `PUBLISHED` courses.
- Refuse to approve or recheck a course that was edited after the admin loaded it.
- Refuse to delete a lecture, quiz or course that students have used, with an error that says why.
- Remove `GET /courses/spec`, because it can filter by any course field, including the status.

## Don't

- Don't replace topics with tags or another table.
- Don't change the category of any course.
- Don't add an API to delete questions or answers.
- Don't check quizzes on the server or give partial scores.
- Don't add other question types, such as fill-in or true/false.
- Don't change who can view and change course content (specs 002 and 003).
- Don't change the WebSocket path `/topic/questions/{id}`. That `topic` belongs to STOMP, not to the `topic` table.
- Don't update `elearning_data.sql`. It is already behind the code.
- Don't add dependencies to `pom.xml`.
- Don't add statuses such as `DRAFT` or `REJECTED`.
- Don't keep a draft copy next to the version on sale.
- Don't change the access of enrolled students (specs 002 and 003). They can still study, take notes and write reviews after a course is taken down.
- Don't cancel existing orders when a course is taken down.
- Don't remove access from students who joined for free because of the old price bug.
- Don't send emails or notifications when a course is approved or refused.
- Don't fix the other fields that are ignored on create, such as `headline`, `description`, `image` and `level`. Clients keep sending them with `PUT`, as today.
- Don't fix the level filter, question deletion, slugs, ratings, query counts or promotions. They come later.

## Rules

### A. Topics

1. The 6 topic APIs no longer exist. The error codes `topic_not_found`, `topic_name_duplicated`, `topic_has_categories`, `topic_has_courses` and `category_has_topics` are removed too.
2. Creating and updating a course no longer needs a topic. The category is still required: a missing `category_id` returns `bad_request` and an unknown one returns `category_not_found`, on create and update. Rules 29 to 31 cover the price and title. If an old client still sends `topic_id`, it is ignored without an error.
3. Courses in responses no longer have `topic_id`. `breadcrumb` changes from `parent category-category-topic` to `parent category-category`. For a category without a parent, the first part stays an empty string as today, for example `-Marketing`.
4. The course search no longer filters by topic. If an old client still sends `topicId`, it is ignored. The other filters stay the same.
5. Deleting a category is still refused while it has child categories or courses.
6. No course is lost or hidden by removing topics. Rules 33 and 34 alone decide which courses the public APIs hide.

### B. Question type

7. `type` has 2 values:

| Value | Shown as | Correct answers |
|---|---|---|
| `SINGLE_CHOICE` | Radio | Exactly 1 |
| `MULTIPLE_CHOICE` | Checkbox | At least 2 |

8. `type`, `title`, `quiz_id` and `answers` are required on create and update. If one is missing or null, the request gets `bad_request`. Any other value of `type` gets `invalid_enum_value`.
9. If the number of correct answers does not fit `type`, the request gets `invalid_correct_answers` and nothing is saved.
10. On update, correct answers are counted over **all answers as they will be after the update**, including stored answers that the request leaves out. For example, if answer A is correct and the request only sends B with `correct: true`, the question has 2 correct answers.
11. On update, `answers: []` keeps every answer as it is. On create, `answers: []` is refused by rule 9.
12. An answer added in an update is saved with the `correct` value that was sent.
13. The `type` of an existing question can be changed. A change from checkbox to radio must also mark the extra correct answers as wrong in the same request.
14. Checks run in this order: the question or quiz exists, access, whether the course is under review (rule 26), `quiz_id`, answer ids, then the number of correct answers. Rule 8 is checked before all of them.
15. If several requests update one question at the same time, the final result still follows rule 7. Rule 46 ensures this, because all edits of one course run one after the other.
16. The public course API still returns no questions, so it does not return their `type` either.

**Existing questions**

17. Questions with 2 or more correct answers become `MULTIPLE_CHOICE`. All others become `SINGLE_CHOICE`.
18. Questions without a correct answer are kept and can still be read. The next update must choose a correct answer to be saved.
19. Students' quiz progress does not change.

### C. Submitting, publishing and selling

**Status changes**

20. Only the steps below exist. Any other step returns `invalid_course_status` and changes nothing, also when the new status equals the current one, except for "Recheck".

| From | Action | Who | Request | To |
|---|---|---|---|---|
| `UNPUBLISHED` | Submit | Owner, admins | `POST .../submit` | `UNDER_REVIEW` |
| `UNDER_REVIEW` | Cancel the submission | Owner | `POST .../unpublish` | `UNPUBLISHED` |
| `UNDER_REVIEW` | Approve | Admins | `PUT .../status` with `PUBLISHED` | `PUBLISHED` |
| `UNDER_REVIEW` | Refuse | Admins | `PUT .../status` with `UNPUBLISHED` and `reason` | `UNPUBLISHED` |
| `PUBLISHED` | Edit content | Owner, admins | The existing edit APIs | Stays `PUBLISHED` |
| `PUBLISHED` | Recheck | Admins | `PUT .../status` with `PUBLISHED` | Stays `PUBLISHED` |
| `PUBLISHED` | Take down | Admins | `PUT .../status` with `UNPUBLISHED` and `reason` | `UNPUBLISHED` |
| `PUBLISHED` | Stop selling | Owner | `POST .../unpublish` | `UNPUBLISHED` |

21. A new course is always `UNPUBLISHED`. A course that was taken down or withdrawn must be submitted again before it can be sold.
22. A course can be submitted only when it has an image, a description, a valid price (rule 29), and at least one lecture with a video. Text with only spaces counts as missing. Otherwise the response is `course_not_ready`, and `message` lists everything that is missing.
23. Refusing and taking down require a `reason` that is not blank and has at most 255 characters. A missing `status` or an invalid `reason` returns `bad_request`.
24. The reason is kept until the course is approved, and then cleared. So admins still see the old reason when the course is submitted again. Cancelling a submission and stopping sales do not change it.
25. Checks run in this order: the course exists, permission, the status step, then the conditions for submitting. Validation of the request itself (`bad_request`) comes before all of them.

**Editing content**

26. While a course is `UNDER_REVIEW`, nobody can edit its content, not even an admin. Every API that creates, updates or deletes content returns `course_under_review`. The owner cancels the submission to continue editing.
27. While a course is `UNPUBLISHED` or `PUBLISHED`, editing its content does not change the status.
28. Permission is checked before rule 26, so another instructor cannot learn that a course is under review.

**Price and title**

29. On create and update, a paid course (`free: false`) needs a `price` of at least 1. Otherwise the response is `bad_request`.
30. A free course (`free: true`) is saved with a null `price`, even if the request sends one.
31. `title` must not be blank and has at most 60 characters. Otherwise the response is `bad_request`.
32. A price change applies to orders created afterwards. Existing orders keep their price, as today. Enrolled students are not affected.

**Public visibility**

33. Search, courses by category, suggestions and best sellers contain only `PUBLISHED` courses. The totals and page counts include only those courses too.
34. `GET /courses/{id}` returns `course_not_found` for a course that is not `PUBLISHED`, the same as for an unknown id. This applies to everyone, including the owner and admins, who have `GET /admin/courses/{id}`.
35. `reason` has a value only in the `/admin/courses` APIs. In `GET /courses/{id}` and `GET /courses/{slug}/learn` it is always `""`.
36. The learning screen, the student's own course list, the cart and orders still show courses that were taken down.

**Cart, orders and free enrollment**

37. A course that is not `PUBLISHED` cannot be added to the cart, ordered or joined for free. All three return `course_not_found` with the course id, and nothing is saved. If one course in an order is refused, the whole order is refused and the cart is unchanged.
38. Enrolled students get the same results as today, also after the course is taken down: `course_already_enrolled` when they add it to the cart or order it, and success when they join a free course again. The enrollment is therefore checked before the status. A course that is paid but not enrolled yet counts as enrolled when ordering, as today.
39. A course that was already in a cart when it was taken down can still be viewed, switched to "buy later" and removed.
40. An order created before the course was taken down can still be paid, and the student is still enrolled. Refusing at that point would take the student's money without giving them the course.

**Rechecking edited courses**

41. `course` gets two times: `content_updated_at`, the last content edit, and `reviewed_at`, the last approval or recheck by an admin.
42. Every successful content change updates `content_updated_at`, including creating and deleting. Status changes do not.
43. `GET /admin/courses/paging?editedSinceReview=true` returns only `PUBLISHED` courses whose `content_updated_at` is after `reviewed_at`, or that were edited and have no `reviewed_at`. It can be combined with `keyword` and `status`. With any other status than `PUBLISHED`, the list is empty. Leaving it out or sending `false` applies no filter.
44. "Recheck" updates `reviewed_at`, so the course leaves that list until the next edit.
45. The `/admin/courses` APIs that return a course also return `content_updated_at` and `reviewed_at`, or null when there is none. `content_updated_at` is returned with its full precision, for example `2026-12-26T10:15:30.123456`, because rule 48 compares it. The public APIs and the learning screen do not return them.

**Concurrent requests**

46. Status changes and content edits of the same course run one after the other. The later request is checked against the latest status.
47. If an admin takes a course down while the instructor is saving an edit, the course ends up taken down. If two admins approve and refuse at the same time, only the results that are valid in the order they ran are saved.

**Approving only what was reviewed**

48. To approve or recheck a course, the admin sends the `content_updated_at` they received when they loaded it. If it differs from the stored value, the request returns `course_content_changed` and nothing changes. The admin loads the course again and decides again.
49. A missing `content_updated_at` counts as null. So it is accepted only for a course that has not been edited since the deployment. Refusing and taking down do not need the field. This check comes after the status step in rule 25.

**Deleting content that students have used**

50. A lecture with student progress, notes or student questions cannot be deleted and returns `lecture_in_use`. A quiz with student progress returns `quiz_in_use`. Nothing is deleted, and the students' data does not change.
51. A course without sections cannot be deleted while it has enrolled students (`course_has_students`), is in an order, paid or not (`course_already_purchased`), or is in a cart (`course_has_carts`). They are checked in this order. These three codes already exist but are not used today.
52. These checks run last, after access, rule 26 and today's checks. A course with sections still returns `course_has_sections`, and a quiz with questions still returns `bad_request`.

## Error codes

Errors keep the project format: HTTP 200, with the error status in `status` and the error code in `data`. They all have `status` `"400"`. `quiz_in_use` already exists but is not used today, and the other six are new:

| Code | `message` |
|---|---|
| `invalid_course_status` | `Course 12 cannot change from UNPUBLISHED to PUBLISHED` |
| `course_not_ready` | `Course 12 is missing: image, description, price, lecture video` |
| `course_under_review` | `Course 12 is under review and cannot be edited` |
| `course_content_changed` | `Course 12 was edited after you loaded it. Load it again before you approve it` |
| `lecture_in_use` | `Lecture 7 has student progress, notes or questions and cannot be deleted` |
| `quiz_in_use` | `Quiz 5 has student progress and cannot be deleted` |
| `invalid_correct_answers` | `SINGLE_CHOICE`: `A single choice question must have exactly 1 correct answer`. `MULTIPLE_CHOICE`: `A multiple choice question must have at least 2 correct answers` |

## Data

| Table | Change |
|---|---|
| `question` | Add `type varchar(255) not null default 'SINGLE_CHOICE'` |
| `course` | Add `content_updated_at timestamp null` and `reviewed_at timestamp null`. Drop the `topic_id` column |
| `category_topic` | Drop the table |
| `topic` | Drop the table |

`ddl-auto: update` adds the new columns, but it does not drop old tables and columns, classify questions or clear old reasons. This needs 3 scripts in `docs/sql/`, run in this order:

| When | What to run |
|---|---|
| Before deploying | Back up the database. Run the price query below and correct the courses it finds. Run `add_question_type.sql` |
| Right after deploying | Run `add_question_type.sql` again, then `clear_published_course_reasons.sql` and `drop_topic_tables.sql` |

If the parts are released separately, each release only needs its own steps. `add_question_type.sql` and `drop_topic_tables.sql` were tried on PostgreSQL 16 with the sample data in `elearning_data.sql`.

**`add_question_type.sql`**: run it **before** deploying. The old code keeps working with this column. Run it once more after deploying, to classify questions created in between.

```sql
BEGIN;

ALTER TABLE public.question
    ADD COLUMN IF NOT EXISTS type varchar(255) NOT NULL DEFAULT 'SINGLE_CHOICE';

UPDATE public.question SET type = 'MULTIPLE_CHOICE'
WHERE type = 'SINGLE_CHOICE'
  AND id IN (SELECT question_id FROM public.answer
             WHERE correct GROUP BY question_id HAVING count(*) > 1);

COMMIT;
```

**`drop_topic_tables.sql`**: run it **after** deploying. It deletes data permanently, so back up the database first.

```sql
BEGIN;

ALTER TABLE public.course DROP COLUMN IF EXISTS topic_id;
DROP TABLE IF EXISTS public.category_topic;
DROP TABLE IF EXISTS public.topic;

COMMIT;
```

- Run it right after deploying. Until then, deleting a category that still has rows in `category_topic` returns `internal_error` because of the foreign key.
- After it has run, there is no way back to the old version without a backup. The old version would create empty tables again, and every course would disappear from the lists because it has no topic.

**`clear_published_course_reasons.sql`** in `docs/sql/` clears old reasons from courses on sale. Run it once after the deployment. Running it again is safe:

```sql
BEGIN;

UPDATE public.course SET reason_refused = NULL
WHERE status = 'PUBLISHED' AND reason_refused IS NOT NULL;

COMMIT;
```

**Before the deployment, find courses with an invalid price** and correct them by hand, because ordering a paid course without a price fails:

```sql
SELECT id, title, status, price FROM public.course
WHERE NOT free AND (price IS NULL OR price < 1);
```

## Examples

`POST /api/v1/admin/questions`:

```json
{
  "title": "Which numbers are even?",
  "quiz_id": 1,
  "type": "MULTIPLE_CHOICE",
  "answers": [
    { "answer_text": "2", "reason": "", "correct": true },
    { "answer_text": "3", "reason": "", "correct": false },
    { "answer_text": "4", "reason": "", "correct": true }
  ]
}
```

Response:

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "id": 1,
    "title": "Which numbers are even?",
    "type": "MULTIPLE_CHOICE",
    "answers": [
      { "id": 1, "answer_text": "2", "reason": "", "correct": true },
      { "id": 2, "answer_text": "3", "reason": "", "correct": false },
      { "id": 3, "answer_text": "4", "reason": "", "correct": true }
    ]
  }
}
```

The same request with `type` set to `SINGLE_CHOICE`:

```json
{
  "status": "400",
  "message": "A single choice question must have exactly 1 correct answer",
  "data": "invalid_correct_answers"
}
```

An instructor submits a course without an image or a video, `POST /api/v1/admin/courses/12/submit`:

```json
{
  "status": "400",
  "message": "Course 12 is missing: image, lecture video",
  "data": "course_not_ready"
}
```

An admin refuses a course, `PUT /api/v1/admin/courses/12/status`:

```json
{ "status": "UNPUBLISHED", "reason": "The video of lecture 3 has no sound" }
```

An admin approves a course, with the `content_updated_at` from `GET /api/v1/admin/courses/12`:

```json
{ "status": "PUBLISHED", "content_updated_at": "2026-12-26T10:15:30.123456" }
```

On success, all three status APIs return:

```json
{ "status": "204", "message": "success", "data": null }
```

## Notes for the plan

### A. Topics

- **Course queries:** remove the topic joins and conditions in `CourseRepository`. One missed join stops the application from starting or makes a query fail, so run the tests against a real database.
- **Cache:** remove `TOPICS_BY_CATEGORY` from `CourseCacheConfig` and from every `@CacheEvict`. Old keys in Redis expire within 1 hour.
- **Access rules:** remove `/api/v1/topics/**` from the public paths in `SecurityFilterChainConfig`.
- **Messages:** remove the `TOPIC_*` lines from `Constants`, `messages.properties` and `messages_vi.properties`.

### B. Question type

- **The `type` column:** use `@Enumerated(EnumType.STRING)`, `nullable = false` and `@ColumnDefault`, like `Student.emailVerified`. Without a default, PostgreSQL refuses to add a `not null` column to a table that has rows.
- **Rule 8:** `QuestionController` has no `@Valid`, so the constraints in `QuestionPostVM` do not run today. Add `@Valid`, and `@NotNull` on `type` and `answers`.
- **Rules 9 and 10:** check before saving, on the merged list of answers.
- **Rule 15:** use the lock on the `course` row from rules 46 and 47 instead of a separate lock on `question`. Take the lock before loading the question's answers. If they are loaded first, the check runs on old data. Don't put the lock on `findByIdReturnAnswers`, because PostgreSQL refuses `FOR UPDATE` on the nullable side of a `left join`.

### C. Submitting, publishing and selling

- **Rules 46 and 47:** lock the `course` row before reading its status, like `findByIdForUpdate` in `StudentRepository`. Every API that edits content must lock the same row. Today `PUT /admin/courses/{id}` has no `@Transactional` and writes the `status` column back, so it can overwrite an admin's takedown.
- **Lock before loading the course.** Hibernate does not refresh a course that is already loaded when it is locked later, for example one reached through `section.getCourse()`. Rule 26 would then check an old status. Find the course id first and lock, or refresh the course while locking.
- **One shared place** for the permission check, rule 26 and the update of `content_updated_at`, so that no API is missed. There are 13 APIs: 2 for courses (update, delete), 3 for sections, 3 for lectures, 3 for quizzes and 2 for questions. Creating a course only has to set the time.
- **Rule 33:** add the condition to both the main query and the `countQuery` of `findByMultiQueryWithKeyword`, to `getSuggestionCourse`, and to `getBestSellerCourses` in the `order` module.
- **Rule 36:** don't add the filter to `getCourseListGetVMById`. The cart, the student's course list and the best sellers share it.
- **Rule 35:** the public and staff APIs share `CourseVM.fromModel`.
- **Cache:** the APIs that change the status or update a course must clear the `COURSE_SEARCH` and `COURSES_BY_CATEGORY` caches, as today. The best sellers cache belongs to the `order` module and expires after 5 minutes, so a course may stay there for up to 5 minutes after it is taken down.
- **Clear the caches after the commit.** These methods get `@Transactional` next to `@CacheEvict`, and the order of the two is not fixed today. If the cache is cleared first, a search at that moment stores the old list again for up to 5 minutes.
- **Rule 48:** PostgreSQL stores microseconds and Java can have more digits. Cut the time to microseconds before saving, so that the value in a response equals the stored one. `DateTimeUtils.convertLocalDateTimeToString` drops everything below a second, so don't use it for this field.
- **Rules 50 and 51:** `course` cannot call `learning`, `discussion` or `order`, because they depend on it. Declare the check in `course` and implement it there, like `EnrollmentLookup`. `existsByCourseId` already exists in `LearningCourseService` and `OrderDetailService`. If a student saves progress during the delete, the foreign key still refuses it, so convert that error to the same code.
- **Permissions:** `/api/v1/admin/courses/**` already lets instructors and admins call `submit` and `unpublish`. Don't put them under `/status`, which is for admins only.
- **Rules 29 and 31:** `CourseController` has no `@Valid`, so the constraints in `CoursePostVM` never run today.
- **Removing `/courses/spec`:** also remove `CourseSpecification`, `CourseSpecificationBuilder`, `SpecSearchCriteria`, `SearchOperation` and `SEARCH_SPEC_OPERATOR` if nothing else uses them.

## Done when

### A. Topics

- [ ] Creating and updating a course without `topic_id` succeeds. Sending `topic_id` also succeeds.
- [ ] Creating or updating a course without `category_id` returns `bad_request`. An unknown one returns `category_not_found`.
- [ ] Course details have no `topic_id`, and `breadcrumb` is `parent category-category`.
- [ ] Searching by keyword and category returns the same `PUBLISHED` courses as before. Sending `topicId` does not change them.
- [ ] `GET /api/v1/admin/courses/paging` counts the same number of courses before and after the script.
- [ ] A `PUBLISHED` course whose `topic_id` is null in the database still appears in the details, the lists and the search.
- [ ] Deleting a category without child categories and courses succeeds. With either of them, it returns the same error as before.
- [ ] No topic code is left in `src`, except the WebSocket path.
- [ ] After `drop_topic_tables.sql`, `topic`, `category_topic` and `topic_id` are gone. Running it again does not fail.

### B. Question type

- [ ] Creating a radio question with 1 correct answer and a checkbox question with 2 succeeds, and the response has `type`.
- [ ] A radio question with 0 or 2 correct answers, and a checkbox question with 0 or 1, get `invalid_correct_answers`. This holds for create and update, and the database is unchanged.
- [ ] A missing `type`, `title`, `quiz_id` or `answers` gets `bad_request`. `"RADIO"` as `type` gets `invalid_enum_value`.
- [ ] Adding a new answer with `correct: true` to a checkbox question saves it as correct.
- [ ] In a radio question where A is correct, a request that only sends B with `correct: true` is refused. A request that sends A as wrong and B as correct succeeds.
- [ ] Changing checkbox to radio with `answers: []` is refused. It succeeds when the extra correct answers are marked as wrong in the same request.
- [ ] Changing `title` with `answers: []` succeeds when the stored answers are already valid.
- [ ] The learning screen and the staff course, section and question details all have `type`.
- [ ] The public course API has no questions.
- [ ] Another instructor gets `unauthorized`, also when the number of correct answers is invalid.
- [ ] An answer id from another question still gets `answer_not_found`.

**Existing data**

- [ ] Starting on an old database that has questions, without running the script, adds the `type` column with `SINGLE_CHOICE` on every question.
- [ ] After `add_question_type.sql`, questions with 2 correct answers are `MULTIPLE_CHOICE`, and those with 0 or 1 are `SINGLE_CHOICE`. Running it again changes nothing.

**Concurrency** (checked on PostgreSQL)

- [ ] Two requests move the correct answer of one radio question to two different answers at the same time. Afterwards the question has exactly 1 correct answer, and no request gets `internal_error`.

### C. Submitting, publishing and selling

**Status changes**

- [ ] The owner submits a complete course, an admin approves it, and it appears in search.
- [ ] Each step in the table of rule 20 works for the right person. Other steps return `invalid_course_status` and leave the database unchanged, for example approving an `UNPUBLISHED` course or submitting twice.
- [ ] A course missing only its image, description, price or video returns `course_not_ready` naming that part. When several are missing, `message` lists all of them.
- [ ] Refusing or taking down without a `reason`, with only spaces or with 256 characters returns `bad_request`. So does the request `{}`.
- [ ] After a refusal and a later approval, `reason` is `""`. While the course is under review again, admins still see the old reason.
- [ ] Another instructor gets `unauthorized` from `submit` and `unpublish`. An admin who is not the owner gets `unauthorized` from `unpublish`. An instructor gets `unauthorized` from `PUT .../status`. Anonymous callers get `unauthenticated`.
- [ ] An unknown id returns `course_not_found` from all three APIs.

**Editing content**

- [ ] Updating the course, sections, lectures, quizzes and questions of a `PUBLISHED` course works, and the course stays `PUBLISHED`.
- [ ] While a course is `UNDER_REVIEW`, each API that creates, updates or deletes content returns `course_under_review` to both the owner and an admin, and the database is unchanged. Another instructor still gets `unauthorized`.
- [ ] After cancelling the submission, the owner can edit again.

**Deleting**

- [ ] Deleting a lecture with progress, a note or a student question returns `lecture_in_use`. Deleting a quiz with progress returns `quiz_in_use`. The database is unchanged, and `content_updated_at` too.
- [ ] A lecture, quiz or course that no student has used can still be deleted.
- [ ] Deleting a course without sections returns `course_has_students`, `course_already_purchased` or `course_has_carts` when it has students, orders or cart items.

**Price and title**

- [ ] Creating a course with `free: false, price: 500000` returns and stores that price.
- [ ] Creating or updating a paid course with a null, zero or negative price returns `bad_request`, and nothing is saved.
- [ ] A free course sent with a price is stored with a null `price`.
- [ ] A null, empty or 61-character `title` returns `bad_request`. 60 characters are accepted.

**Public visibility**

- [ ] `UNPUBLISHED` and `UNDER_REVIEW` courses are not in search, courses by category, suggestions or best sellers, and `total_elements` does not count them.
- [ ] `GET /courses/{id}` for both kinds returns `course_not_found` to an anonymous caller, a student, the owner and an admin.
- [ ] A course that was just taken down is gone from search on the next request, also when the result was cached.
- [ ] A course on sale with an old `reason_refused` in the database returns `reason` as `""` in the public detail and the learning screen.
- [ ] The public APIs and the learning screen do not contain `content_updated_at` or `reviewed_at`.
- [ ] `GET /courses/spec` no longer returns any course.

**Selling**

- [ ] `UNPUBLISHED` and `UNDER_REVIEW` courses, paid and free, return `course_not_found` when added to the cart, ordered or joined for free, and nothing is saved.
- [ ] An order with one course on sale and one taken down is refused, with no order, no payment and no change to the cart.
- [ ] A course is taken down after an order was created: once the order is paid, the student is enrolled and can study.
- [ ] A student enrolled in a course that was taken down still sees it in their course list, can open the learning screen, and gets the results in rule 38.
- [ ] A cart with a course that was taken down can still be viewed, and that course can be removed.

**Rechecking**

- [ ] After approval, a course is not in `editedSinceReview=true`. It appears after creating, updating or deleting a section, lecture or quiz, or creating or updating a question. It disappears when an admin sends `PUBLISHED`.
- [ ] A course on sale since before the deployment is not in the list until its first edit.
- [ ] The filter works together with `status` and `keyword`. Instructors see only their own courses.
- [ ] New drafts, submitted courses and courses that were taken down are not in `editedSinceReview=true`.
- [ ] The admin loads a course and the instructor then edits it. Approving or rechecking with the old `content_updated_at` returns `course_content_changed`, and `status` and `reviewed_at` are unchanged. With the new value it succeeds.
- [ ] The same holds when the owner cancels, edits and submits again before the admin approves.
- [ ] Rechecking a course that was never edited since the deployment succeeds without `content_updated_at`.

**Concurrency** (tested on PostgreSQL)

- [ ] An admin takes a course down while `PUT /admin/courses/{id}` is running: after both requests, the course is `UNPUBLISHED`.
- [ ] A submission at the same time as a lecture edit: the edit is either saved before the course becomes `UNDER_REVIEW`, or refused with `course_under_review`.
- [ ] Two admins approve and refuse at the same time: the status and reason match, no `PUBLISHED` course has a refusal reason, and neither request gets `internal_error`.
- [ ] An instructor deletes a lecture while a student saves progress for it: the delete either succeeds or returns `lecture_in_use`, never `internal_error`.

### All parts

- [ ] `docs/main-flows.md`, `docs/README.md`, `docs/system-design/erd.md`, `docs/system-design/api-reference.md` and `docs/system-design/frontend-integration.md` match these changes. They no longer mention topics, and they describe the question `type`.
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Impact on existing work

- **The website (`elearning_ui`) must be updated when the API is ready.** Between the two releases, staff cannot create courses or edit their landing page (both forms require a topic), open courses that are not on sale in the editor, add quiz questions, submit a course, or approve one that was edited.
- **Clients that create a paid course** must send `price` in the `POST`. The website sends it only in the `PUT` that follows, so creating a paid course returns `bad_request`.
- **Clients that approve or recheck a course** must send `content_updated_at` and handle `course_content_changed`.
- **Clients must send `type`.** A client that is not updated gets `bad_request` when it creates or updates a question.
- **Clients must stop calling the topic APIs.** Afterwards, anonymous callers get `unauthenticated`. Admins get `internal_error`, as for any other unknown path.
- **Clients that split `breadcrumb` on `-`** no longer get a third part.
- **Clients that check checkbox questions** decide what counts as correct. Suggestion: only when every correct answer and no wrong answer is chosen.
- **Existing tests:** delete the 3 topic test files. The category, course, question and `JsonCachesTest` tests must drop topics or add `type`.
- **Courses that are `UNPUBLISHED` because they were edited** do not go back on sale by themselves. Their owners must submit them.
- **Admins can no longer publish directly from `UNPUBLISHED`.** The course must be submitted first. Admins can submit it themselves.
- **Clients that refuse a course** must always send a `reason`.
- **Clients that preview unpublished courses** must use `GET /admin/courses/{id}` instead of `GET /courses/{id}`.
- **The cart does not show which courses are no longer on sale.** Students find out when they order, from the id in `message`.

## Open questions

None.

## Known risks, not covered

- **Courses are harder to tell apart.** Topics were more detailed than categories. In the sample data, 32 of 33 courses are in the same category, and only the topic separated Java, React and HTML. Afterwards, students can only find them by title.
- **An answer added by mistake cannot be deleted,** because there is no API for it. The instructor can only change its text or mark it as wrong.
- **Enrolled students can see the correct answers** in the response, because the client checks them (spec 002).
- **Old questions without a correct answer** are still shown to students until the instructor fixes them.
- **Answers added in earlier updates** may be wrongly stored as wrong. The script cannot tell which ones, so instructors need to review them.
- **Content edited after approval is visible to students at once,** before an admin rechecks it.
- **A course on sale can be edited until it no longer meets the conditions,** for example by deleting all lectures. The conditions are checked only on submit.
- **A course in a promotion, or with an old review from a student who is not enrolled,** still returns `internal_error` when it is deleted.
- **The list shows only that a course was edited,** not what changed.
- **Students who joined for free because of the old price bug keep their access.**
- **Very small or very large prices** may be refused by VNPay. This spec only checks that the price is at least 1.
- **Reviews of unpublished courses** can still be read through `GET /reviews/search/{courseId}` by anyone who knows the id.
