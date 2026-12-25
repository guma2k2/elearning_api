# 003: Only people with access can change course content, reviews and discussions

**Status:** Approved on 2026-12-25. Implemented (all four steps).
**Modules:** `course`, `learning`, `discussion`, `review`, `order`

## Context

What the code does today:

| Item | Create | Update | Delete |
|---|---|---|---|
| Note | Enrolled student (spec 002) | Author | Author |
| Review | **Any student** | Author | No endpoint |
| Lecture question | **Any student** | Author | Author or admin, if unanswered |
| Student answer | **Any student** | Author | Author or admin |
| Staff answer | **Any instructor or admin** | Author | Author or admin |
| Cart item | **Any student, also for a course they are enrolled in** | Cart owner | Cart owner |
| Course | Any instructor or admin, who becomes the owner | **Any instructor or admin** | **Any instructor or admin** |
| Section, lecture, quiz | **Any instructor or admin, in any course** | **Same** | **Same** |
| Quiz question with its answers | **Any instructor or admin, in any course** | **Same** | No endpoint |

The author checks already work. These gaps remain:

- **Enrollment** is not checked for reviews, lecture questions and student answers.
- **Course ownership** is not checked for any change to course content. An instructor can overwrite or delete another instructor's lectures.
- **Quiz answers are looked up by id alone.** Updating a question can change an answer that belongs to another question, in any course. Checking the owner of the question does not stop this.
- **Double purchase:** a student can add to the cart, order and pay for a course they are already enrolled in.
- **Reading discussions** is open to every logged-in account, for every course.

## Terms

- **Enrolled:** the student has a `learning_course` record for the course.
- **Owner:** the instructor who created the course (`course.user`).
- **Author:** the account that wrote the note, review, question or answer.
- **Course content:** the course itself and its sections, lectures, quizzes, quiz questions and their answers.
- **Lecture question:** a question a student asks about a lecture (`/question-lecture`). It is not a quiz question (`/admin/questions`).

## Do

- Require enrollment to create or update a note, review, lecture question or student answer.
- Limit changes to course content, and staff answers to students, to the course owner and admins.
- Limit reading a course's lecture questions and answers to enrolled students, the owner and admins.
- Refuse a course the student is already enrolled in, both in the cart and in an order.
- Reuse the enrollment check and the owner-or-admin check from spec 002.

## Don't

- Don't require enrollment to use the cart. It holds courses the student has not bought yet.
- Don't require enrollment to delete. Authors can always delete their own notes, lecture questions and answers.
- Don't replace the author checks. The new checks are added to them.
- Don't let admins or course owners edit text that someone else wrote.
- Don't add new endpoints, such as deleting a review or a quiz question.
- Don't change who can publish courses, approve reviews or read reviews.
- Don't delete or change existing data, such as reviews written without enrollment or cart items for owned courses.
- Don't create module cycles. `learning` already depends on `review` and `order`, so neither can call `learning`. The plan decides how they check enrollment. `discussion` may already depend on `learning`.
- Don't change URLs, request formats or successful responses.
- Don't change the WebSocket channel or how payments are handled. They get their own specs.
- Don't update `docs/system-design` yet.

## Rules

**Notes, reviews, lecture questions and student answers**

1. To create or update one, the student must be enrolled in the course it belongs to. Otherwise they get `course_not_enrolled` and nothing is saved.
2. The course is found from the stored lecture, question or review. On update, course, lecture and question ids in the request body are ignored, as today.
3. Only the author can update. Anyone else gets `unauthorized`, whether they are enrolled or not.
4. Deleting works as today: the author without an enrollment check, and an admin for lecture questions and answers. An answered lecture question still returns `question_already_answered`.
5. This replaces the rule in spec 002 that left editing own notes open.
6. A course's price and publication status don't matter. Only enrollment counts.
   Sending one's own review for approval again (`PUT /admin/reviews/{id}/status`) counts as an update, so it needs enrollment too. Admins can still set any status.

**Staff answers**

7. Only the course owner and admins can create a staff answer. Another instructor gets `unauthorized`.
8. Only its author can edit a staff answer, and only while they are the course owner or an admin. An instructor who answered in another instructor's course earlier gets `unauthorized` when editing that answer, but can still delete it. Admins can delete any staff answer.
9. A student who calls a staff answer endpoint, or a staff account that creates a lecture question or student answer, gets `unauthorized` instead of today's `internal_error`.

**Reading lecture questions and answers**

10. The lists by lecture, section and course are returned only to enrolled students, the course owner and admins. Other students get `course_not_enrolled`, and other instructors get `unauthorized`.
11. The role of the account decides which check applies. A student whose email matches an instructor's is still checked as a student.

**Course content**

12. Only the owner and admins can update or delete a course, or create, update or delete its sections, lectures, quizzes and quiz questions. Another instructor gets `unauthorized` and nothing changes.
13. The course is found from the stored parent: the section's course, the lecture's or quiz's section, and the question's quiz. An id in the request cannot redirect the check to another course.
14. Any instructor can still create a new course and becomes its owner. An admin's change does not change the owner.
15. When a quiz question is updated, every answer id sent must belong to that question. Otherwise the request gets `answer_not_found` and nothing is changed, including the title and the other answers.
16. Existing limits stay, such as refusing to delete a course with sections.

**Cart and orders**

17. Adding a course the student is already enrolled in returns a new error, `course_already_enrolled`, and nothing is added.
18. An order that contains such a course is refused with the same error. No order or payment is created, and the cart is unchanged.
19. Cart items for courses the student already owns can still be listed, updated and deleted.

**Errors**

20. The access check comes before any other business check, so a refused caller learns nothing about the content.
21. An unknown id returns the matching error instead of `internal_error`: `course_not_found`, `lecture_not_found`, `question_lecture_not_found`, `answer_not_found` or `review_not_found`. Requests that ignore an unknown id today, such as deleting a missing note or answer, keep doing so.

## Done when

Errors keep the project format: HTTP 200, with the error status in `status` and the error code in `data`.

**Notes, reviews, lecture questions and student answers**
- [ ] For each of the four, an enrolled student can create and update their own, also when the course is not published.
- [ ] For each of them, a student who is not enrolled, or is enrolled only in another course, gets `status` `"403"` and `course_not_enrolled` on create and on update, and the stored data is unchanged.
- [ ] Sending the id of a course the student is enrolled in does not help them update an item in another course.
- [ ] Another enrolled student gets `unauthorized` when updating or deleting someone else's item.
- [ ] An author who is not enrolled can delete their own note, lecture question and answer.
- [ ] A student who is not enrolled gets `course_not_enrolled` when sending their own review for approval again, and its status is unchanged. An enrolled student can, and an admin can still set any status.
- [ ] An admin can delete any lecture question or answer, but gets `unauthorized` when editing one.

**Staff answers and reading**
- [ ] The owner and an admin can answer a student's question. Another instructor and a student get `unauthorized`.
- [ ] An instructor with an earlier answer in another instructor's course gets `unauthorized` when editing it, and can delete it.
- [ ] Each of the three lists returns questions and answers to an enrolled student, the owner and an admin.
- [ ] Each list refuses a student who is not enrolled (`course_not_enrolled`) and another instructor (`unauthorized`), without returning any content.
- [ ] A student with the same email as the course owner, who is not enrolled, is refused.

**Course content**
- [ ] The owner and an admin can create, update and delete sections, lectures and quizzes, create and update quiz questions, and update and delete the course.
- [ ] For each of those operations, another instructor gets `unauthorized`, and the database is unchanged.
- [ ] An instructor cannot add a section, lecture, quiz or question to another instructor's course by sending its id.
- [ ] Updating a question with an answer id from another question returns `answer_not_found`, and neither question changes.
- [ ] After an admin edits a course, its owner is the same.
- [ ] Creating a course works as before for any instructor.

**Cart and orders**
- [ ] A student who is not enrolled can add a course, change it to "buy later", delete it and order it, as before.
- [ ] For an enrolled student, adding the course returns `course_already_enrolled`, for paid and free courses.
- [ ] An order with one owned and one new course is refused, with no order, no payment and no change to the cart.
- [ ] A student can delete a cart item for a course they already own.

**Errors**
- [ ] Each unknown id in rule 21 returns its own error, not `internal_error`.
- [ ] Anonymous callers get `unauthenticated` on every endpoint in this spec.

**Concurrency**
- [ ] A review, question or answer sent while the enrollment is being saved is either refused with `course_not_enrolled` or saved completely. Once the enrollment is saved, the next request succeeds.
- [ ] An order sent while the enrollment for the same course is being saved is either created or refused with `course_already_enrolled`, never `internal_error` and never half saved.
- [ ] A student with two enrollment records for a course can use all of these like any other enrolled student.

**Finish**
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Impact on existing work

- The frontend must handle `course_not_enrolled` for reviews, questions, answers and discussion lists, and `course_already_enrolled` in the cart and at checkout.
- Discussion lists shown on a public course page will stop loading for visitors who are not enrolled.
- Instructors who work together on one course can no longer edit it, unless they are the owner or an admin. There is no co-instructor feature.
- A cart that contains an owned course cannot be ordered until the student removes that item.

## Open questions

None.

## Known risks, not covered

- **Live answers are open to everyone:** the WebSocket channel `/topic/questions/{id}` sends new answers to anyone who subscribes, and anyone can post to it, even without logging in. Posted messages are shown live but not saved. Rule 10 does not cover this. To be covered by a separate spec, because it needs a login for WebSocket connections.
- **Paying twice through two orders:** a student can create two orders for a course before paying for either, then pay both. To be covered by a separate spec, because it changes payments and may need refunds.
- **Several reviews per student:** nothing stops a student from reviewing a course more than once. The student's own course list then fails with `internal_error`.
- **Edited reviews stay published:** changing an approved review does not send it back for approval.
- **New quiz answers lose their `correct` value:** when a question is updated, a newly added answer is always saved as wrong.
- **Lectures with progress, notes or questions:** what happens when one is deleted has not been checked.
