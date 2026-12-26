# 010: Course search, lists and content management

**Status:** Approved on 2026-12-26. Removing the email from the public review API was added the same day. Later that day it was checked against the code of spec 009, which changed rules 4 and 12, the plan notes and the known risks. A second check that day added rules 35 to 39 and changed rules 3, 8, 17 and 28, the first script and the plan notes.
**Modules:** `course`, `review`, `learning`, `order`, `discussion`, and error handling in `common/exception`
**Depends on:** spec 009, which is already on `dev`. "Rule 009-26" means rule 26 of `docs/specs/009-remove-topic-question-type.md`. This spec replaces rule 009-50 and the quiz part of rule 009-52.

The spec has two parts that can be released separately:

- **A. Search and lists:** the level filter, ratings, number of queries, paging and order.
- **B. Content management:** deleting lectures, quizzes, questions and answers; slugs; saving and validating all data.

| API | Endpoint | Who | Change |
|---|---|---|---|
| Search courses | `GET /api/v1/courses/search` | Everyone | The `level` filter works, ratings are returned, `pageSize` is limited |
| Courses by category | `GET /api/v1/courses/category/{categoryName}` | Everyone | Ratings are returned, `pageSize` is limited |
| Best sellers, cart, my courses | `GET /api/v1/orders/beseller-courses`, `/carts`, `/learning-course/student` | As today | Ratings are returned |
| Course detail | `GET /api/v1/courses/{id}`, `GET /api/v1/admin/courses/{id}` | As today | Ratings are returned |
| Staff course list | `GET /api/v1/admin/courses/paging` | As today | Last updated first, `pageSize` is limited |
| Reviews of a course | `GET /api/v1/reviews/search/{courseId}` | Everyone | Counts and returns only approved reviews, without the students' email or the refusal reason. `pageSize` is limited |
| Write, edit a review | `POST /api/v1/reviews`, `PUT /api/v1/reviews/{id}` | As today | `rating_star` must be 1 to 5. Editing an approved review sends it back for approval |
| Delete a question (new) | `DELETE /api/v1/admin/questions/{id}` | Course owner, admins | Deletes the question and its answers |
| Delete an answer (new) | `DELETE /api/v1/admin/questions/{questionId}/answers/{answerId}` | Course owner, admins | Deletes one answer |
| Delete a lecture, quiz or section | `DELETE /api/v1/admin/lectures/{id}`, `quizzes/{id}`, `sections/{id}` | As today | Hides it instead of removing it. Works even when students have used it, but a course on sale keeps at least one lecture with a video |
| Create a course or lecture | `POST /api/v1/admin/courses`, `POST /api/v1/admin/lectures` | As today | Saves all the data sent |
| Create, update a section, lecture, quiz or question | The existing APIs | As today | Validates the data and allows longer content |

## Context

### A. Search and lists

- **The level filter always returns `internal_error`,** because the query receives text while `level` is an enum.
- **Ratings are always 0** in every course API, even for courses with reviews.
- **Unapproved reviews are visible and counted.** `GET /reviews/search/{courseId}?ratingStar=5` also returns reviews that wait for approval. The percentage per star and the `ratingStar` filter of the course search count them too.
- **Students' email addresses are public.** `GET /reviews/search/{courseId}` returns the email of every reviewer, without a login.
- **Old refusal reasons are public.** A review that was refused and later approved still returns the admin's reason in the same API.
- **An approved review can be edited without a new approval.** The new text and stars are public at once.
- **`rating_star` accepts any number,** such as 1000.
- **My courses fails for a student with two reviews of one course.** The query expects at most one, so the whole list returns `internal_error`.
- **Too many queries.** A page of 10 courses with 10 sections each takes 212 SQL statements, measured before spec 009. The loop that causes it is still there.
- **`pageSize` has no limit,** also in the public review API. 1,000,000 is accepted. 0, or a negative `pageNum`, returns `internal_error`.
- **The staff list shows the least recently updated courses first.**

### B. Content management

- **A quiz with questions cannot be deleted** and returns `bad_request`, because no API deletes questions. So its section and course cannot be deleted either.
- **A lecture or quiz that students have used cannot be deleted.** Since spec 009 it returns `lecture_in_use` or `quiz_in_use`. One student is enough, so an instructor cannot remove an outdated lecture.
- **Slugs can be duplicated.** "Spring Boot" and "Spring-Boot" get the same slug, and then the learning screen of both courses returns `internal_error`.
- **Slugs keep special characters.** The sample data has the slug `HTML/CSS-cho-người-mới-bắt-đầu-2023`, and the `/` breaks the path.
- **Lecture text holds only 255 characters.** Longer text returns `internal_error`. The same applies to quiz descriptions, questions, answers and explanations.
- **Course descriptions hold only 1,000 characters in older databases,** such as `elearning_data.sql`. The code declares `TEXT`, but `ddl-auto: update` does not change the column.
- **Creating a course saves only `title`, the category and the price. Creating a lecture saves only `title` and `number`.** The other fields are ignored without an error.
- **A negative `duration` is saved,** and makes the total duration wrong.
- **The finished percentage counts quizzes that are not finished,** because the quiz count ignores `finished`.

## Decisions

- Deleting a lecture or quiz hides it, to keep students' progress and notes.
- Ratings count only approved reviews.
- The public review API does not return students' email addresses.
- Existing courses keep their slug. Only duplicate or broken slugs are changed.
- A page has at most 50 courses or reviews, and a larger size is an error.
- A course on sale keeps at least one lecture with a video. The owner stops selling it before deleting the last one.
- Editing an approved review sends it back for approval.
- A student can still review a course more than once. My courses shows the newest review.

## Terms

- **Hidden:** the row stays in the database with a `deleted_at`, but the APIs treat it as if it did not exist.
- **Approved review:** a review with status `PUBLISHED`.
- **Course card:** the short form of a course in search, by category, best sellers, the cart and my courses. `GET /api/v1/users/{id}`, for admins, returns it too.
- **My courses:** the list of courses a student is enrolled in.

## Do

- Fix the level filter, ratings, paging and list order.
- Load a whole page with a fixed number of queries instead of querying for each course.
- Use only approved reviews in the public APIs.
- Remove the student's email from the public review API.
- Send edited reviews back for approval, and accept only 1 to 5 stars.
- Keep at least one lecture with a video in a course on sale.
- Allow deleting questions and answers, and deleting quizzes and lectures that students have used, without losing the students' data.
- Create clean and unique slugs.
- Save all data when a course or lecture is created.
- Return `bad_request` instead of `internal_error` for invalid content.
- Add indexes for the foreign keys of course content, and for `review.course_id`.

## Don't

- Don't add accent-insensitive search, ranking by relevance or Elasticsearch.
- Don't store ratings in the `course` table.
- Don't add APIs to view or restore hidden content.
- Don't remove students' progress, notes or discussion questions.
- Don't change when a course can be deleted: a course with visible sections still cannot be, and rule 009-51 stays.
- Don't change the slug when a course is renamed, so that students' old links keep working.
- Don't add drag-and-drop ordering, and don't change the `number` field.
- Don't apply promotions to prices, and don't grade quizzes on the server.
- Don't reduce the queries of the course detail and the learning screen. They load one course at a time.
- Don't add dependencies to `pom.xml`.

## Rules

### A. Search and lists

**Filters and paging**

1. `level` accepts `Beginner`, `Intermediate`, `Expert` and `AllLevel`, and can be sent more than once. A course matches if it has any of the values. Leaving it out or sending it empty (`level=`) applies no filter. The same goes for an empty `free`.
2. Any other value of `level` or `status` returns `invalid_enum_value`. A parameter of the wrong type, such as `pageNum=abc`, returns `bad_request`.
3. `pageNum` is at least 0, and `pageSize` is 1 to 50. Otherwise the response is `bad_request`. This applies to search, courses by category, the staff list and `GET /reviews/search/{courseId}`. The default values stay the same.
4. The staff list is sorted by `updated_at`, newest first. For equal times, the higher `id` comes first. This also applies with `editedSinceReview=true`. As today, editing a section, lecture, quiz or question does not change `updated_at`, so it does not move the course. Search still shows the newest courses first, as today.

**Ratings**

5. `average_rating` is the average of the approved reviews, rounded half up to 1 decimal, so 4.25 becomes 4.3. `rating_count` is the number of approved reviews. Both are 0 for a course without any.
6. Both fields are correct in every course card and in both course detail APIs. The staff list and the learning screen still return 0, as today.
7. The `ratingStar` filter compares with the `average_rating` that is shown. A course shown with 4.5 is in the results of `ratingStar=4.5`.
8. `GET /reviews/search/{courseId}` returns only approved reviews, with or without `ratingStar`. The percentages per star count only approved reviews too. `student` has no `email` field, whoever calls the API. `id`, `first_name`, `last_name`, `photo` and `role` stay. `reason` is always `""`.
9. Students still see their own review that waits for approval in my courses. Admins still see all reviews in the review management list, with the student's email.

**Number of queries**

10. The number of SQL statements for search, courses by category, best sellers and the cart does not grow with the number of courses, sections or items. Search uses at most 6 for a page.
11. The item total, total duration, order and other fields of the course cards stay the same as before, except the ratings.

### B. Content management

**Deleting lectures, quizzes and sections**

12. Deleting a lecture or quiz hides it, whether students have used it or not. A quiz with questions can be deleted, and its questions are hidden with it. `lecture_in_use` and `quiz_in_use` are no longer returned.
13. A section can be deleted only when it has no visible lecture or quiz. Otherwise the response is `section_has_items`. Deleting a section hides it too.
14. Hidden content does not appear in the public outline, the learning screen or the staff APIs. It does not count towards the item total, the total duration or the conditions for submitting a course (rule 009-22).
15. Updating hidden content, adding content to a hidden section or quiz, and saving progress, adding a note or asking a discussion question on a hidden lecture or quiz all return the matching not-found error, and nothing is saved.
16. Deleting a hidden lecture again succeeds, as it does today for an unknown id. Deleting a hidden quiz or section again returns `quiz_not_found` or `section_not_found`.
17. Existing progress, notes and discussion questions are kept. Students can still view, edit and delete their own notes. Discussion questions of a hidden lecture no longer appear in the lists by lecture, section and course. Editing, deleting and answering them by id works as today.
18. The finished percentage counts only visible lectures and quizzes, and only those that are `finished`. The result is always between 0 and 100. It is 0 for a course without items.

**Deleting questions and answers**

19. Deleting a question removes it for good, with its answers. Students' quiz progress does not change. A quiz may have no questions left.
20. An answer can be deleted only if the remaining answers still follow rule 009-7. Otherwise the response is `invalid_correct_answers`. For example, before deleting the only correct answer of a single choice question, another answer must be marked as correct.
21. An `answerId` that does not belong to `questionId` returns `answer_not_found`. An unknown question returns `question_not_found`.
22. Every deletion follows spec 009: only the course owner and admins (009-28), refused while the course is under review (009-26), updates `content_updated_at` (009-42), and runs one after the other with other changes to the course (009-46).

**Slugs**

23. The slug of a new course contains only `a-z`, `0-9` and `-`: Vietnamese accents are removed, `đ` becomes `d`, letters become lowercase, and every run of other characters becomes one `-`, with none at the start or end. "Lập trình C#/.NET" becomes `lap-trinh-c-net`. If nothing is left, the slug is `course`.
24. If the slug is taken, `-2`, `-3` and so on is added until it is unique.
25. Existing courses keep their slug, except slugs that are duplicated, empty, or contain characters that break the path (`/ \ ? # % ;`). Of the courses with the same slug, the one with the lowest `id` keeps it.
26. The database refuses two courses with the same slug.

**Create and update**

27. Creating a course also saves `headline`, `description`, `objectives`, `requirements`, `target_audiences`, `image` and `level`. These fields are optional. An empty `image` is saved as null.
28. Creating a lecture also saves `video`, `lecture_details` and `duration`. `video` and `lecture_details` are optional and can be added later with `PUT`. `duration` must be sent, as today.
29. Invalid data returns `bad_request`, and nothing is saved:

| Field | Condition |
|---|---|
| Lecture `title` | Not blank, at most 80 characters |
| Section and quiz `title` | Not blank, at most 255 characters |
| Question `title`, `answer_text` | Not blank, at most 2,000 characters |
| Answer `reason`, quiz `description` | At most 2,000 characters |
| `lecture_details` | At most 20,000 characters |
| `duration` | At least 0 |
| `headline`, `image`, `video`, `objective`, and each line of `objectives`, `requirements` and `target_audiences` | At most 255 characters |
| `category_id`, `course_id`, `section_id`, `quiz_id` | Required |

30. Creating or updating a course with an unknown category returns `category_not_found`.
31. An unknown quiz returns `quiz_not_found`, not `lecture_not_found`. Creating a quiz in an unknown section returns `section_not_found`.

**Concurrent requests**

32. Two requests that create courses with different titles but the same slug at the same time both succeed, with two different slugs.
33. Two requests that create courses with the same title at the same time: one succeeds and the other gets `course_title_duplicated`.
34. A student who saves progress or a note while the lecture is being deleted either succeeds or gets `lecture_not_found`, never `internal_error`.

**Reviews**

35. When a student edits an approved review, its status becomes `UNDER_REVIEW`. It leaves the public list and the ratings until an admin approves it again. Editing a review with another status does not change the status, as today.
36. `rating_star` must be 1 to 5 when a review is created or edited. Otherwise the response is `bad_request` and nothing is saved.
37. If a student has several reviews of a course, my courses shows the one created last, whatever its status. For equal times, the higher `id` wins. All approved reviews still count in the ratings.
38. My courses still returns the `reason` of the student's own review.

**Courses on sale**

39. A `PUBLISHED` course keeps at least one visible lecture with a video. Deleting the last one, or removing its video with `PUT`, returns `course_not_ready`, and nothing changes. This applies to admins too. The course must be taken off sale first. Lectures without a video and quizzes can always be deleted. Of two requests that delete the last two such lectures at the same time, only one succeeds.

## Error codes

Errors keep the project format: HTTP 200, with the error status in `status` and the error code in `data`. There is one new code, with `status` `"400"`. It replaces the `bad_request` that deleting a section returns today. `lecture_in_use` and `quiz_in_use` are removed. Rule 39 uses the existing `course_not_ready`, with the message `Course 12 is missing: lecture video`:

| Code | `message` |
|---|---|
| `section_has_items` | `Section 5 has lectures or quizzes and cannot be deleted` |

## Data

| Table | Change |
|---|---|
| `section`, `lecture`, `quiz` | Add `deleted_at timestamp null` |
| `course` | `slug` is unique (`uk_course_slug`) |
| `lecture`, `quiz`, `question`, `answer` | 5 content columns become `text` |
| `course` | `description` becomes `text`, where it is still `varchar(1000)` |
| `section`, `lecture`, `quiz`, `question`, `answer` | Indexes on `course_id`, `section_id`, `section_id`, `quiz_id`, `question_id` |
| `review` | Index on `course_id` |

`ddl-auto: update` adds the columns and indexes, but it does not change column types, and it cannot add the unique constraint while there are duplicates. So two scripts are needed in `docs/sql/`. Run both **before** the deployment. Running them again is safe. Both were tested on PostgreSQL 15 with `elearning_data.sql` plus duplicate, empty and null slugs.

**`widen_content_columns.sql`**

```sql
BEGIN;

ALTER TABLE public.course ALTER COLUMN description TYPE text;
ALTER TABLE public.lecture ALTER COLUMN lecture_details TYPE text;
ALTER TABLE public.quiz ALTER COLUMN description TYPE text;
ALTER TABLE public.question ALTER COLUMN title TYPE text;
ALTER TABLE public.answer ALTER COLUMN answer_text TYPE text;
ALTER TABLE public.answer ALTER COLUMN reason TYPE text;

COMMIT;
```

**`make_course_slugs_unique.sql`**

```sql
BEGIN;

WITH ranked AS (
    SELECT id, slug, row_number() OVER (PARTITION BY slug ORDER BY id) AS position
    FROM public.course
), cleaned AS (
    SELECT id, trim(BOTH '-' FROM regexp_replace(
        regexp_replace(normalize(replace(lower(coalesce(slug, '')), 'đ', 'd'), NFD), '[\u0300-\u036f]', '', 'g'),
        '[^a-z0-9]+', '-', 'g')) AS base
    FROM ranked
    WHERE position > 1 OR slug IS NULL OR slug = '' OR slug ~ '[/\\?#%;]'
)
UPDATE public.course c
SET slug = CASE WHEN cleaned.base = '' THEN 'course' ELSE cleaned.base END || '-' || c.id
FROM cleaned WHERE cleaned.id = c.id;

ALTER TABLE public.course DROP CONSTRAINT IF EXISTS uk_course_slug;
ALTER TABLE public.course ADD CONSTRAINT uk_course_slug UNIQUE (slug);

COMMIT;
```

- A changed slug ends with the course `id`, for example `html-css-cho-nguoi-moi-bat-dau-2023-13`. In the sample data, only this course changes.
- Between the script and the deployment, the old version returns `internal_error` when a new course would get a duplicate slug. Before, the course was created but broke the learning screen.
- **After a rollback to the old version,** hidden content is visible again, because the old version does not know `deleted_at`.

## Examples

`GET /api/v1/courses/search?level=Beginner&level=Expert&ratingStar=4`, one course in `content`:

```json
{
  "id": 12,
  "title": "Lập trình C#/.NET",
  "level": "Beginner",
  "slug": "lap-trinh-c-net",
  "total_lectures": 20,
  "average_rating": 4.3,
  "rating_count": 8
}
```

The other fields are unchanged and left out here.

`DELETE /api/v1/admin/questions/7/answers/21`, when 21 is the only correct answer:

```json
{
  "status": "400",
  "message": "A single choice question must have exactly 1 correct answer",
  "data": "invalid_correct_answers"
}
```

## Notes for the plan

- **Rule 1:** change `List<String>` to `List<ELevel>` in the controller, service and repository. This was tried: filtering by one and by several values works. An empty list returns no courses, so it must become null before the query.
- **Rule 3:** `@Min` and `@Max` on a `@RequestParam` throw `HandlerMethodValidationException`. `GlobalExceptionHandler` does not handle it, so it would return `internal_error`. Handle it there.
- **Rule 2:** `GlobalExceptionHandler` does not handle `MethodArgumentTypeMismatchException`. Handling it there makes every other API return `bad_request` for a parameter of the wrong type too.
- **Rules 5 and 7:** the search query already uses `Review` by entity name in JPQL. The `course` module must not import code from `review`, because `review` depends on `course`.
- **Rule 7:** `ratingStar` is a `Float` today. In PostgreSQL, 4.3 as a `real` is larger than 4.3 as a `numeric`, so a course shown with 4.3 is missing from `ratingStar=4.3`. The same happens for 1.1, 2.2, 4.4, 4.9 and others, but not for 4.5. Use `BigDecimal`, and compare it with the average rounded to 1 decimal.
- **Rule 8:** `ReviewVM` is also the response when a student creates or updates their own review, and `UserGetVM` is also used by the admin list and by `discussion`. Use a separate record for the public API instead of removing `email` from these two.
- **Rule 10:** add a method that loads many course cards from a list of ids and keeps their order, and use it instead of calling `getCourseListGetVMById` in a loop. My courses should use it as well, but the student's progress and review are still queried per course.
- **Rule 10, eager loading:** `Course.user`, `Course.category` and `Category.parent` are loaded eagerly. The cart query loads courses without them, so each new instructor or category adds a query. Fetch them in the same query, or load only the course ids.
- **Rule 10, test:** Spring Data skips the count query when the first page is not full. Use a `pageSize` larger than the number of courses when comparing 1 and 10 courses, and a full page to check the limit of 6.
- **Rule 4:** `getPageableCourses` calls `sort.descending()` but ignores the result, so the order is ascending.
- **Rule 12:** remove `requireLectureUnused` and `requireQuizUnused` from `ContentUseCheck` and its implementations, the `DiscussionUseCheck` class, the `existsBy...` queries only they use, and the `DataIntegrityViolationException` handling in the lecture and quiz deletes. Keep `requireCourseUnused`.
- **Rules 14 to 17:** write the `deleted_at` condition explicitly in the queries. `@SQLRestriction` on `Lecture` could make students' notes disappear, because notes are joined with their lecture.
- **Rule 14, `left join fetch`:** a `deleted_at` condition in the `where` of `findByIdReturnSections` or `findByIdLectures` removes the whole course or section when all its items are hidden. It would also load only part of a collection that has `orphanRemoval`. Load the visible items with separate queries.
- **Rules 14 to 16:** the `findCourseId` queries of sections, lectures, quizzes and questions run before every edit. If they skip hidden content, most of rules 15 and 16 follow. `findVideoIdsByCourseId` must skip it too, because submitting a course uses it.
- **Rule 15, after the lock:** `findCourseId` runs before the course is locked. The query that loads the item after the lock must skip hidden content too, because another request may have hidden it in between.
- **Rule 18:** progress is not unique per student and item, so two requests at the same time can save two finished rows. Count distinct lectures and quizzes.
- **Rules 19 to 22:** start with `CourseEdits.startContentEdit`, like the other content edits, and check the remaining answers with `requireCorrectAnswers` in `QuestionServiceImpl`. An update keeps the answers that the request leaves out, so the new API is the only way to delete one.
- **Rules 14 and 18:** the queries to change are in `course`, `learning` and `discussion`. `learning` and `discussion` use `findEntityById` of lectures and quizzes to check that an item exists.
- **Deleting a course:** the `course_has_sections` check counts only visible sections. Hidden sections, lectures and quizzes are removed for good with the course.
- **Rule 15:** existing notes can still be edited, so refuse only when a note is created.
- **Rules 24, 32 and 33:** `CourseServiceImpl.create` is not `@Transactional` today and has to be. Checking first and saving later is not enough for concurrent requests. A PostgreSQL advisory lock in the transaction that creates the course is one option. The database constraint is the last line of defense.
- **Rule 33** also applies when a course is renamed, because `title` is already unique.
- **Constraint name:** declare `uk_course_slug` in `@Table(uniqueConstraints = ...)`, so that Hibernate does not create a second constraint with another name.
- **Cache:** search results without a keyword are cached for 5 minutes and cleared only when a course changes. A review that was just approved or a new item can appear up to 5 minutes late, as today.
- **Rules 29 and 30:** spec 009 already did rule 30, `@Valid` in `CourseController` and `QuestionController`, and the required `category_id` and `quiz_id`. `SectionController`, `LectureController` and `QuizController` still need `@Valid`. A blank question `title` is still accepted. Answers are nested in the question, so `answers` needs `@Valid` too.
- **Rule 37:** `findByStudentAndCourse` returns an `Optional` and fails when there are two reviews. Sort and take the first.
- **Rule 39:** check it after `CourseEdits.startContentEdit`, which locks the course. `findVideoIdsByCourseId` treats a blank video as missing in `requireReady`, so do the same here. Refuse only when the changed lecture has a video itself, so that older courses on sale without any video can still be edited.

## Done when

### A. Search and lists

- [ ] Filtering by one and by several `level` values returns the right courses. `level=` returns the same as leaving it out. `level=abc` returns `invalid_enum_value`.
- [ ] Combining `level`, `free`, `ratingStar`, `categoryName` and `keyword` returns the right courses and `total_elements`.
- [ ] `pageSize` 1 and 50 work. 0, 51, -1, `pageNum=-1` and `pageNum=abc` return `bad_request` in all three lists and in `GET /reviews/search/{courseId}`.
- [ ] The course whose information was updated last is first in the staff list, with and without `editedSinceReview=true`. Paging repeats and skips no course.
- [ ] A course with 2 approved reviews of 4 and 5 stars and a 1-star review waiting for approval has `average_rating` 4.5 and `rating_count` 2 in every course card and both detail APIs.
- [ ] That course is in `ratingStar=4.5` and not in `ratingStar=5`. A course with reviews of 4, 4 and 5 stars is shown with 4.3 and is in `ratingStar=4.3`. A course with only unapproved reviews has a rating of 0 and is not in `ratingStar=1`.
- [ ] `GET /reviews/search/{courseId}` returns no unapproved review, with and without `ratingStar`. The percentages do not count them.
- [ ] No review from `GET /reviews/search/{courseId}` has an `email` field in `student`, for anonymous callers, students and admins, with and without `ratingStar`. The name and photo are still there.
- [ ] The review management list of admins still has the email.
- [ ] A student still sees their own unapproved review in my courses.
- [ ] After a student edits an approved review, it is `UNDER_REVIEW`, gone from the public list and not in the ratings. It counts again after an admin approves it. Editing a refused review keeps it refused.
- [ ] `rating_star` 0, 6 and -1 return `bad_request` on create and update. 1 and 5 work.
- [ ] A review that was refused and then approved has `reason` `""` in `GET /reviews/search/{courseId}`. My courses still returns the reason of a refused review.
- [ ] My courses works for a student with two reviews of one course and shows the newest one.
- [ ] A test counts the SQL statements: searching 10 courses with 10 sections each uses at most 6. For search, courses by category, best sellers and the cart, 1 course and 10 courses use the same number.
- [ ] Item totals, durations and order in the lists are the same as before. Best sellers keep their order.

### B. Content management

**Deleting**

- [ ] A lecture with progress, notes and discussion questions can be deleted. That data is still in the database.
- [ ] A quiz with questions and progress can be deleted, and the progress is still in the database.
- [ ] For a course without students, orders or carts: deleting a quiz with questions, then the section, then the course all succeed.
- [ ] A course with enrolled students whose sections are all hidden still returns `course_has_students`.
- [ ] A section with one lecture or quiz left returns `section_has_items`, and nothing changes.
- [ ] Deleted lectures, quizzes and sections are gone from the public outline, the learning screen, the staff course detail and the section detail. Item totals and durations go down correctly.
- [ ] Each action in rule 15 on hidden content returns the not-found error, and the database is unchanged.
- [ ] Students can still view, edit and delete notes of a deleted lecture. Its discussion questions are gone from the three lists.
- [ ] A student who finished 2 of 4 items has 50%. After one finished item is deleted, it is 33%. A quiz that is not `finished` does not count. After the course is taken off sale and all items are deleted, it is 0.
- [ ] Deleting a question also deletes its answers. Quiz progress does not change.
- [ ] In a course on sale, deleting the only lecture with a video, or removing its video with `PUT`, returns `course_not_ready` to the owner and to an admin, and nothing changes. Both work after the owner stops selling, or when another visible lecture has a video.
- [ ] Deleting a wrong answer works. Deleting the only correct answer of a single choice question, or one of 2 correct answers of a multiple choice question, returns `invalid_correct_answers`.
- [ ] An answer of another question returns `answer_not_found`.
- [ ] For all 5 delete APIs: another instructor and a student get `unauthorized`, an anonymous caller gets `unauthenticated`, and a course under review returns `course_under_review`. The database is unchanged.
- [ ] After deleting content of a course on sale, the course appears in `editedSinceReview=true`.

**Slugs**

- [ ] "Lập trình C#/.NET" gets `lap-trinh-c-net`, "Đường dẫn" gets `duong-dan`, and "###" gets `course`.
- [ ] "Spring Boot", "Spring-Boot" and "spring boot!" get `spring-boot`, `spring-boot-2` and `spring-boot-3`. The learning screen of all three opens.
- [ ] Renaming a course does not change its slug.
- [ ] After the script, no slug is duplicated, empty or has a character listed in rule 25. Other slugs are unchanged. Running it again changes nothing.

**Create and update**

- [ ] After creating a course and a lecture with all fields, the staff API returns all of them.
- [ ] `lecture_details` of 20,000 characters and a question of 2,000 characters are saved in full, also in an existing database. So is a course description of 5,000 characters. One more character returns `bad_request`.
- [ ] Each condition in rule 29 has a test with an invalid value, for both create and update. No request gets `internal_error`.
- [ ] An unknown category, section or quiz returns the code in rules 30 and 31.

**Concurrency** (tested on PostgreSQL)

- [ ] Rules 32, 33 and 34 hold when two requests run at the same time.
- [ ] Two requests delete two correct answers of a multiple choice question with 3 correct answers at the same time: only one succeeds.
- [ ] Two requests delete the last two lectures with a video of a course on sale at the same time: only one succeeds.

### Finish

- [ ] A new database, and an existing one after the scripts, both have the indexes, `uk_course_slug` and the `text` columns.
- [ ] `docs/main-flows.md`, `docs/system-design/erd.md`, `docs/system-design/api-reference.md` and `docs/system-design/frontend-integration.md` match these changes.
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Impact on existing work

- **Clients that send a `pageSize` above 50,** also for reviews, get `bad_request`.
- **Clients that read `student.email` from the public review API** no longer get it. They should use `student.id` to tell students apart.
- **Clients that handle `lecture_in_use` and `quiz_in_use`** no longer receive them, because the delete succeeds.
- **Existing tests:** `CourseDeletionTest` expects these two codes, and `bad_request` for a quiz with questions. Those cases change to the new rules.
- **Review counts and percentages per star can go down,** because unapproved reviews no longer count.
- **A student's finished percentage can go down** if it counted unfinished quizzes, or go up when an item they had not finished is deleted.
- **Students who edit an approved review** no longer see it in public until it is approved again. Clients no longer need to send it for approval themselves.
- **Notes of a deleted lecture** return only its `lecture_id`, so clients cannot show its title and must handle an id that is not in the outline.
- **Old links to courses whose slug changed** stop working. Clients that take the slug from the API are not affected.
- **Clients that send data when creating a course or lecture** see it saved right away. A later `PUT` works as before.

## Open questions

None.

## Known risks, not covered

- **Searching without accents finds nothing.** "lap trinh" does not find "Lập trình".
- **`%` and `_` in a keyword** act as wildcards, so searching for `%` returns every course.
- **An item deleted by mistake** can be restored only by changing the database.
- **A course with students, orders or cart items** still cannot be deleted (rule 009-51). Stop selling it instead.
- **A course in a promotion, or with an old review from a student who is not enrolled,** still returns `internal_error` when it is deleted, as in spec 009.
- **A student can review a course more than once** (spec 003), and every approved review counts.
- **An admin can approve a review while the student is editing it,** and so approve text or stars they have not seen.
- **Discussion questions and answers still include email addresses,** so people with access to a course can see each other's email.
- **Two items with the same `number`** have no fixed order between them.
