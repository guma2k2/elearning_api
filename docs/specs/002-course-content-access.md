# 002: Only people with access can see and use course content

**Status:** Approved on 2026-12-25. Implemented (all three steps).
**Modules:** `course`, `learning`

| API | Endpoint | Who | Returns |
|---|---|---|---|
| Course detail (existing) | `GET /api/v1/courses/{id}` | Everyone, no login needed | Outline only |
| Learning screen (existing) | `GET /api/v1/courses/{slug}/learn` | Enrolled students, course owner, admins | Full content |
| Staff course detail (new) | `GET /api/v1/admin/courses/{id}` | Course owner, admins | Full content |
| Section detail (existing) | `GET /api/v1/admin/sections/{id}` | Course owner, admins | Full content of the section |
| Question detail (existing) | `GET /api/v1/admin/questions/{id}` | Course owner, admins | Question with its answers |
| Lecture progress (existing) | `POST /api/v1/learning-lectures` | Enrolled students | No content, as today |
| Quiz progress (existing) | `POST /api/v1/learning-quizzes` | Enrolled students | No content, as today |
| Add a note (existing) | `POST /api/v1/notes` | Enrolled students | The note, as today |

## Context

The course detail and the learning screen build their response with the same code, and neither limits what it returns.

- **Course detail** is public. For every lecture it returns `video_id` (the value the player uses to load the video) and `lecture_details`. For every quiz it returns all questions, with the correct answer and the explanation. Nobody needs to buy a course to get its content.
- **Learning screen** requires a login but never checks enrollment. Any account that knows the slug gets the full course, and the slug is shown in the public course detail.
- **Section and question detail** are open to every instructor, so any instructor can read the content of any course.
- **Progress and notes** can be saved by any student for any lecture or quiz, enrolled or not.

Staff have no endpoint of their own for a full course. Any staff screen that uses the public one loses videos and quizzes once this change is made, so a new endpoint is added.

## Terms

- **Outline:** all course and section fields as today. For each item: `id`, `type`, `title`, `number` and `updated_at`, plus `duration` and `formatted_duration` for lectures and `description` for quizzes.
- **Protected content:** `video_id`, `lecture_details`, and quiz `questions` with their answers, `correct` and `reason`.
- **Full content:** the outline plus the protected content, in the same format as today.
- **Enrolled:** the student has a `learning_course` record for the course, from a completed order or from joining a free course.
- **Owner:** the instructor who created the course (`course.user`).

## Do

- Return only the outline from the public course detail, to every caller.
- Check access on the server before the learning screen returns anything.
- Add a staff endpoint that returns the full content to the owner and admins.
- Limit the section and question details to the owner of their course and admins.
- Check enrollment before saving lecture progress, quiz progress or a new note.

## Don't

- Don't return different public responses by role. An owner, an admin and an enrolled student get the same outline as an anonymous visitor.
- Don't accept a course's price, publication status or a paid order as proof of access. Only enrollment counts for students.
- Don't enroll a student automatically when they open a course.
- Don't make the `course` module depend on `learning`. `learning` already depends on `course`, and `ModulithStructureTest` rejects cycles. The plan decides how the check is done.
- Don't change the learning screen's URL or the format of its successful response.
- Don't add free preview lectures.
- Don't add a unique constraint on enrollments yet. Existing duplicates need cleaning up first.
- Don't delete progress or notes that students saved earlier without being enrolled.
- Don't change how notes are read, edited or deleted. Those already work only on the student's own notes.
- Don't hide unpublished courses or refusal reasons here. They get their own spec.
- Don't update `docs/system-design` yet. Its descriptions of these endpoints will be out of date until a later change.

## Rules

**Public course detail**

1. The response never contains protected content, whoever calls it and whatever the course's price or status.
2. Totals (`total_lecture_course`, `total_duration_course`), item order and durations stay the same as today.
3. Protected fields are left out of the JSON. They are not sent as `null` or as empty lists.

**Learning screen**

4. An enrolled student gets the full content.
5. A student who is not enrolled gets a new error, `course_not_enrolled`, with `status` `"403"`. This applies to paid and free courses alike. For a free course they join first with `POST /learning-course`.
6. The owner and any admin get the full content without being enrolled. Another instructor gets `unauthorized`.
7. An enrolled student keeps access when the course is no longer published. Editing a course sets it to `UNPUBLISHED`, so any other rule would lock out paying students after each edit.
8. Access comes from the logged-in account, never from a request parameter.
9. A refusal contains no course data. An unknown slug still returns `course_not_found`.
10. `section_id`, `curriculum_id` and `type` point to the first item of the course, skipping empty sections. If the course has no items, all three are `null` and the course is still returned.
11. A student with more than one enrollment record for a course has access like any other enrolled student.

**Staff course, section and question details**

12. The owner and admins get the full content, in the format these responses have today. The staff course detail uses the format the public course detail has today.
13. Another instructor gets `unauthorized`. Students are refused with the same error, and anonymous callers get `unauthenticated`.
14. An unknown id returns `course_not_found`, `section_not_found` or `question_not_found`.

**Progress and notes**

15. A student who is not enrolled in the course that the lecture or quiz belongs to gets `course_not_enrolled`, and nothing is saved. This applies to new records and to updates of existing progress.
16. As on the learning screen, an enrolled student can save progress and notes when the course is not published.
17. An unknown lecture returns `lecture_not_found`, as today. An unknown quiz returns `quiz_not_found` instead of today's `internal_error`.

## Done when

Errors keep the project format: HTTP 200, with the error status in `status` and the error code in `data`.

**Public course detail**
- [ ] For a course with lectures and quizzes, the JSON contains none of `video_id`, `lecture_details`, `questions`, `answers`, `correct` or `reason` inside `curriculums`, at any depth.
- [ ] This holds for an anonymous caller, an enrolled student, the owner and an admin.
- [ ] It holds for free and paid courses.
- [ ] Section and item titles, numbers, order, durations, quiz descriptions and course totals are unchanged.
- [ ] An unknown id returns `course_not_found`.

**Learning screen**
- [ ] An enrolled student gets the videos, lecture details, questions and answers, in the same format as before.
- [ ] A student who is not enrolled gets `status` `"403"` and `data` `"course_not_enrolled"`, for a paid and for a free course.
- [ ] After `POST /learning-course` for a free course, the same student gets the full content.
- [ ] After a completed order, the student gets the full content.
- [ ] A student with an unpaid order, or enrolled only in another course, gets `course_not_enrolled`.
- [ ] The owner and an admin get the full content without enrollment. Another instructor gets `unauthorized`.
- [ ] An enrolled student still gets the content of an `UNPUBLISHED` or `UNDER_REVIEW` course.
- [ ] After an email change, an enrolled student still has access.
- [ ] An anonymous caller gets `unauthenticated`, and an unknown slug returns `course_not_found`.
- [ ] For a course with no sections, or only empty ones, the owner gets the course with `section_id`, `curriculum_id` and `type` set to `null`, not `internal_error`.
- [ ] When the first section is empty, they point to the first item of the next section that has one.

**Staff course, section and question details**
- [ ] For each of the three endpoints, the owner and an admin get the full content.
- [ ] For each of them, another instructor and a student get `unauthorized`, and an anonymous caller gets `unauthenticated`. None of them receive any content.
- [ ] For an admin, an unknown id returns `course_not_found`, `section_not_found` or `question_not_found`.
- [ ] `PUT` and `DELETE /admin/courses/{id}` keep working as before.

**Progress and notes**
- [ ] An enrolled student can save lecture progress, quiz progress and a note, also for an unpublished course.
- [ ] A student who is not enrolled, or enrolled only in another course, gets `course_not_enrolled` from each of the three endpoints, and nothing is saved.
- [ ] A student who saved progress before without being enrolled can no longer update it, and the old record is unchanged.
- [ ] An unknown lecture returns `lecture_not_found`, and an unknown quiz returns `quiz_not_found`.
- [ ] Reading, editing and deleting own notes works as before.

**Concurrency**
- [ ] A learning screen request made while the enrollment is being saved returns either `course_not_enrolled` or the full content, never partial content or `internal_error`. Once the enrollment is saved, the next request succeeds.
- [ ] A student with two enrollment records for the same course still gets the content and can save progress and notes, not `internal_error`.

**Finish**
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Impact on existing work

- Staff screens that load a course from `GET /courses/{id}` must switch to `GET /admin/courses/{id}`. Release both sides together, or those screens lose videos and quizzes.
- **An editor still using the outline could erase content:** `PUT /admin/lectures/{id}` overwrites `video` and `lecture_details` with whatever it receives, including nothing.
- The frontend must handle `course_not_enrolled` on the learning screen, for example by offering to buy or join the course.
- The public course page must not expect `questions` in a quiz.
- The learning screen must handle a course with no items.
- For free courses, the frontend must call `POST /learning-course` before opening the learning screen.
- Enrollment after a payment is saved in the background, so the learning screen can refuse a student for a moment right after paying.
- The frontend must handle `course_not_enrolled` when it saves progress or notes.
- `GET /admin/sections/{id}` uses the same code as the public detail and must keep returning full content to the owner and admins.

## Open questions

None.

## Known risks, not covered

- **Leaked videos stay reachable:** the API has already exposed these values to everyone. If a video plays from a public URL, anyone who saved the address can still watch it. Closing that needs private storage with expiring links.
- **Enrolled students can see quiz answers:** the client checks the answers, so the learning screen has to include the correct ones.
- **Changes by other instructors:** this spec covers reading only. Whether an instructor can edit another instructor's courses, sections, lectures or quizzes needs its own check.
- **Unpublished courses:** the public course detail still shows courses that are not published, and the admin's reason for refusing one (the course-level `reason`). To be covered by a separate spec.
- **Duplicate enrollments:** the database still allows them. A unique constraint can follow once existing duplicates are cleaned up.
- **Duplicate slugs:** nothing keeps slugs unique. "Spring Boot" and "Spring-Boot" get the same slug, and so does a new course that reuses the old title of a renamed one. The learning screen then returns `internal_error` for both courses. No content leaks.
- **Repeated progress records:** saving unfinished lecture progress adds a new record each time instead of updating the last one. The finished percentage is not affected.
