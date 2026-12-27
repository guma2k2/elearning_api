# 014: Learning progress and certificates

**Status:** Approved by thuan on 2026-12-27. The choices are listed under "Settled questions".
**Modules:** `learning`, `course`
**Depends on:** spec 010, which is already on `dev`.
**Related:** "Rule 010-18" means rule 18 of `docs/specs/010-course-search-and-content.md`. This spec replaces that rule, and the statement in specs 002 and 009 that the client checks quizzes.

The server decides which items are finished, and issues a certificate when a student completes a course. The spec has 4 parts:

- **A. Progress:** save and return progress and notes correctly.
- **B. Quizzes:** the server grades them.
- **C. Videos:** the server counts the watched time.
- **D. Certificates:** issuing, verifying and revoking.

| API | Endpoint | Who | Change |
|---|---|---|---|
| Learning screen | `GET /api/v1/courses/{slug}/learn` | As today | Returns progress. Hides correct answers until the student has passed the quiz |
| My courses | `GET /api/v1/learning-course/student` | Students | Has an order, the enrollment date and the certificate status |
| Save lecture progress | `POST /api/v1/learning-lectures` | Students | The server decides whether it is finished. Returns data |
| Submit a quiz | `POST /api/v1/learning-quizzes/{quizId}/attempts` | Students | **New** |
| Save quiz progress | `POST /api/v1/learning-quizzes` | Students | **Removed**, replaced by submitting a quiz |
| Notes | `/api/v1/notes` | Students | Validated, ordered, and with the lecture title |
| Get a certificate | `POST /api/v1/certificates` | Students | **New** |
| My certificates | `GET /api/v1/certificates` | Students | **New** |
| Verify a certificate | `GET /api/v1/certificates/{code}` | Everyone | **New** |
| Create, update a lecture | `POST /api/v1/admin/lectures`, `PUT /api/v1/admin/lectures/{id}` | As today | Refuses a video without a duration |
| Revoke a certificate | `PUT /api/v1/admin/certificates/{code}/revoke` | Admins | **New** |

## Context

"Reproduced" means that it was reproduced on `dev` with PostgreSQL.

- **The learning screen does not return saved progress,** and always starts at the first item (reproduced). It did before commit `619bbd0`.
- **A finished item can become unfinished** when the client sends `finished: false` (reproduced).
- **Two requests at once create 2 progress rows.** Every later save for that item then returns `internal_error` (reproduced).
- **Every save of an unfinished lecture adds a new row** (reproduced).
- **The video position and notes are not validated.** A note longer than 500 characters returns `internal_error` (reproduced).
- **The server trusts the client completely.** Sending `finished: true` is enough to finish an item. The correct quiz answers are also in the response.
- **There are no certificates.**

## Decided

- The product will offer certificates.
- All changes are in one spec.
- Videos: the server adds up the watched seconds, and 90% finishes the lecture (rules 24 to 26). Passing the 90% point alone is not enough, and watched segments are not stored.

## Terms

- **Item:** a lecture or quiz that is visible, meaning not deleted.
- **Gradable question:** a question with at least one correct answer.
- **Gradable quiz:** a quiz with at least one gradable question.
- **Lecture with a video:** a lecture with a `video_id` and a `duration` above 0.
- **Required item:** every visible lecture and every visible gradable quiz.
- **Passed:** at least 80% of the gradable questions are correct in one attempt.

## Do

- Return the correct progress and the last position.
- Keep one progress row per student and item.
- Grade quizzes and count watched time on the server.
- Issue certificates with a public verification link, and let admins revoke them.

## Don't

- Don't create certificate PDFs or images on the server. The client draws them from the API data.
- Don't send an email for a certificate.
- Don't let admins or instructors change the 80% and 90% limits.
- Don't limit the number of quiz attempts or the time for one.
- Don't store the answers a student chose, only the result.
- Don't try to stop students who leave a video running, or who let someone else study for them.
- Don't add an API to restore a revoked certificate.
- Don't show students' progress to instructors.
- Don't reduce the queries per course in the list of my courses (accepted in spec 010).
- Don't add dependencies to `pom.xml`.
- Don't update `docs/main-flows.md` and `docs/system-design`.

## Rules

### A. Progress and notes

**Saving progress**

1. A student has at most one progress row per lecture and per quiz.
2. A finished item stays finished, also when the student watches it again, fails a later quiz attempt, or the instructor edits it.
3. Permission to save stays as today: the student must be enrolled (`course_not_enrolled`), and the item must be visible (`lecture_not_found`, `quiz_not_found`).

**Learning screen**

4. For students, each lecture has the saved `finished` and `watching_second`. Each quiz has `finished` and `best_score`, the highest score from 0 to 100, or null without an attempt.
5. `section_id`, `curriculum_id`, `type` and `second_watched` point to the item used last **in this course** that is still visible. For a quiz, `second_watched` is 0. Without any progress it is the first item, as today.
6. The course owner and admins see the content as today, with empty progress.

**Percentage**

7. `percent_finished` is the number of finished required items divided by the number of required items, rounded down. A course without required items has 0. A quiz that is not gradable does not affect it. `total_lectures` in the course card does not change.
8. The percentage goes down when the instructor adds an item, and up when an item the student has not finished is deleted.

**My courses**

9. The course with the latest activity comes first. Activity is the last saved progress, or the enrollment date without any progress. Courses with neither come last. On a tie, the later enrollment comes first.
10. `enrolled_at` is added. Old enrollments have no date, so it is null for them.
11. A student is enrolled at most once per course. The database refuses duplicates.

**Notes**

12. `content` must not be blank and has at most 500 characters. `second` is 0 or more. Otherwise the API returns `bad_request` and saves nothing.
13. Lists are ordered by section, then item, then `second`, then `id`.
14. Each note also has `lecture_title`, even when the lecture has been deleted.

### B. Quizzes

15. The student sends all chosen answers in one attempt. A question that is left out, or sent without any answer, counts as wrong.
16. A single choice question is correct when exactly one answer is chosen and it is the correct one. A multiple choice question is correct when all correct answers and no wrong ones are chosen. There are no partial points.
17. Questions without a correct answer do not count.
18. The score is correct questions × 100 / gradable questions, rounded down. Passing finishes the quiz.
19. Attempts are unlimited, also after passing. Each one is stored with the number of correct questions, the number of questions, whether it passed, and the time.
20. The result has the score, whether it passed, and which questions were right or wrong. **The correct answers and reasons are included only when the quiz is finished.** Otherwise a student could submit an empty attempt to get the answers.
21. On the learning screen, `correct` and `reason` are also left out of the answers until the student has finished the quiz. The course owner and admins always see them.
22. A question that is not in the quiz returns `question_not_found`. An answer that is not in the question returns `answer_not_found`. This also happens when the instructor has just deleted a question, and the client should then reload the quiz.
23. A missing `answers`, or the same question twice, returns `bad_request`. A quiz that is not gradable returns `quiz_not_gradable`. Nothing is saved in the cases of rules 22 and 23.

### C. Videos

24. The server stores `watched_second`, the number of watched seconds that count. Each save adds the **smallest** of these three numbers, and never less than 0:
    - the new position minus the position saved last time
    - the real time since the last save, times 2 (which allows playing at 2x)
    - 120 seconds
25. The first save of a lecture only stores the position and adds nothing.
26. A lecture with a video is finished when `watched_second` reaches at least 90% of `duration`. The server ignores the `finished` that the client sends.
27. A lecture without a video, or with a `duration` of 0, is finished when the client sends `finished: true`.
28. A negative `watching_second` returns `bad_request`. For a lecture with a video, a value above `duration` is stored as `duration`.
29. The response has `finished`, `watching_second` and `watched_second`, so the client can update at once.
30. When the instructor changes `duration`, an unfinished lecture is checked again at the next save.
49. Saving a lecture that has a `video` with a `duration` of 0 returns `bad_request`, and nothing is saved. Otherwise students could finish it themselves (rule 27). A lecture without a video can still have a `duration` of 0. Existing lectures do not change until they are edited.

### D. Certificates

**Issuing**

31. The student sends `course_id` to get a certificate. The server checks in this order:
    1. Not enrolled: `course_not_enrolled`.
    2. A certificate exists: it is returned. If it was revoked: `certificate_revoked`.
    3. The course has no gradable quiz: `certificate_not_available`.
    4. A required item is not finished: `certificate_not_ready`.
    5. The student has no first or last name: `student_name_required`.
32. Check 4 looks at each item, not at the percentage. Free courses and courses that are no longer on sale also give certificates.
33. A student has at most one certificate per course.
34. A certificate stores copies of the student's name, the course title and the instructor's name, and the time it was issued. Changing these names later does not change it.
35. Items that the instructor adds, edits or deletes later do not affect an issued certificate.
36. The code has 16 characters, uppercase letters and digits. It is created with a secure random generator and cannot be guessed.

**Viewing and verifying**

37. The list of my courses has `certificate_status` and `certificate_code`:

| `certificate_status` | Meaning |
|---|---|
| `NOT_AVAILABLE` | The course has no gradable quiz |
| `IN_PROGRESS` | Some items are not finished |
| `READY` | The certificate can be requested |
| `ISSUED` | Issued, with a `certificate_code` |
| `REVOKED` | Revoked |

38. "My certificates" returns all certificates of the student, newest first, including revoked ones.
39. Anyone with the code can see the student's name, course title, instructor's name, time of issue and `revoked`, without logging in. The response has no email, id or reason for revoking. An unknown code returns `certificate_not_found`.

**Revoking**

40. An admin revokes by code, with a `reason` that is not blank and has at most 255 characters. The time, the admin and the reason are stored.
41. Revoking again succeeds and keeps the details of the first time.
42. A student cannot get a revoked certificate for that course again.

**Permissions**

43. Only students can call the student APIs in the first table, and they see only their own data. Only admins can revoke. The wrong role gets `unauthorized`, and a caller who is not logged in gets `unauthenticated`.

### Concurrent requests

44. Two requests save progress at once, also for the first time: there is one row, and the same period is not counted twice.
45. Two attempts for a quiz are sent at once: both are stored. One that passes is enough to finish the quiz.
46. Two requests for a certificate are sent at once: both get the same certificate.
47. An item is deleted while progress or an attempt is saved: it is either saved or returns the not-found error.
48. None of these cases returns `internal_error`.

## Error codes

There are 6 new codes, all with `status` `"400"`:

| Code | `message` |
|---|---|
| `quiz_not_gradable` | `Quiz 5 has no question that can be graded` |
| `certificate_not_available` | `Course 12 does not offer a certificate` |
| `certificate_not_ready` | `You still have 3 items to finish in course 12` |
| `certificate_revoked` | `Your certificate for course 12 was revoked` |
| `certificate_not_found` | `Certificate K7M2QX9RT4WB8HNC not found` |
| `student_name_required` | `Add your first and last name to your profile first` |

## Data

| Table | Change |
|---|---|
| `learning_lecture` | Adds `watched_second`. `(student_id, lecture_id)` is unique |
| `learning_quiz` | `(student_id, quiz_id)` is unique |
| `learning_course` | Adds `enrolled_at`. `(student_id, course_id)` is unique |
| `note` | `content` holds 500 characters, also in an old database |
| `quiz_attempt` | **New.** One row per attempt |
| `certificate` | **New.** `code` and `(student_id, course_id)` are unique |

**`docs/sql/add_learning_certificates.sql`** merges duplicate rows and then adds the constraints. **Stop the old version, run the script, then start the new version.** If the old version still runs after the script, students who save progress get `internal_error`, because it breaks the constraints. The script deletes the duplicate rows, so back up the database first.

```sql
BEGIN;

ALTER TABLE public.learning_lecture ADD COLUMN IF NOT EXISTS watched_second integer NOT NULL DEFAULT 0;
ALTER TABLE public.learning_course ADD COLUMN IF NOT EXISTS enrolled_at timestamp(6);
ALTER TABLE public.note ALTER COLUMN content TYPE varchar(500);

CREATE TABLE IF NOT EXISTS public.quiz_attempt (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    student_id bigint NOT NULL REFERENCES public.student (id),
    quiz_id bigint NOT NULL REFERENCES public.quiz (id),
    correct_count integer NOT NULL,
    question_count integer NOT NULL CHECK (question_count > 0),
    passed boolean NOT NULL,
    submitted_at timestamp(6) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_quiz_attempt_student_quiz ON public.quiz_attempt (student_id, quiz_id);

CREATE TABLE IF NOT EXISTS public.certificate (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    code varchar(16) NOT NULL,
    student_id bigint NOT NULL REFERENCES public.student (id),
    course_id bigint NOT NULL REFERENCES public.course (id),
    student_name varchar(50) NOT NULL,
    course_title varchar(255) NOT NULL,
    instructor_name varchar(255) NOT NULL,
    issued_at timestamp(6) NOT NULL,
    revoked_at timestamp(6),
    revoked_by bigint,
    revoked_reason varchar(255),
    CONSTRAINT uk_certificate_code UNIQUE (code),
    CONSTRAINT uk_certificate_student_course UNIQUE (student_id, course_id)
);

-- Keeps one row per student and lecture: finished if any copy was, with the position of the latest copy.
UPDATE public.learning_lecture l
SET finished = m.finished, watching_second = m.watching_second, access_time = m.access_time
FROM (
    SELECT min(id) AS id, bool_or(finished) AS finished, max(access_time) AS access_time,
           (array_agg(watching_second ORDER BY access_time DESC NULLS LAST, id DESC))[1] AS watching_second
    FROM public.learning_lecture
    GROUP BY student_id, lecture_id
    HAVING count(*) > 1
) m
WHERE l.id = m.id AND l.student_id IS NOT NULL AND l.lecture_id IS NOT NULL;

DELETE FROM public.learning_lecture l
USING public.learning_lecture d
WHERE d.student_id = l.student_id AND d.lecture_id = l.lecture_id AND d.id < l.id;

UPDATE public.learning_quiz q
SET access_time = m.access_time
FROM (SELECT min(id) AS id, max(access_time) AS access_time
      FROM public.learning_quiz GROUP BY student_id, quiz_id HAVING count(*) > 1) m
WHERE q.id = m.id AND q.student_id IS NOT NULL AND q.quiz_id IS NOT NULL;

DELETE FROM public.learning_quiz q
USING public.learning_quiz d
WHERE d.student_id = q.student_id AND d.quiz_id = q.quiz_id AND d.id < q.id;

-- Quizzes finished before the server checked the answers have to be taken again.
UPDATE public.learning_quiz q
SET finished = false
WHERE q.finished AND NOT EXISTS (
    SELECT 1 FROM public.quiz_attempt a
    WHERE a.student_id = q.student_id AND a.quiz_id = q.quiz_id AND a.passed);

DELETE FROM public.learning_course c
USING public.learning_course d
WHERE d.student_id = c.student_id AND d.course_id = c.course_id AND d.id < c.id;

ALTER TABLE public.learning_lecture DROP CONSTRAINT IF EXISTS uk_learning_lecture_student_lecture;
ALTER TABLE public.learning_lecture ADD CONSTRAINT uk_learning_lecture_student_lecture UNIQUE (student_id, lecture_id);
ALTER TABLE public.learning_quiz DROP CONSTRAINT IF EXISTS uk_learning_quiz_student_quiz;
ALTER TABLE public.learning_quiz ADD CONSTRAINT uk_learning_quiz_student_quiz UNIQUE (student_id, quiz_id);
ALTER TABLE public.learning_course DROP CONSTRAINT IF EXISTS uk_learning_course_student_course;
ALTER TABLE public.learning_course ADD CONSTRAINT uk_learning_course_student_course UNIQUE (student_id, course_id);

COMMIT;
```

- Duplicate progress rows become one: finished if any of them was, with the latest position.
- Finished lectures stay finished. **Quizzes finished the old way become unfinished,** because the client reported the result itself.
- The script was run twice on PostgreSQL 15 with `elearning_data.sql` and some added duplicates. 26 lecture progress rows became 15. The duplicates in all three tables were merged correctly. A quiz passed the new way was not reset by the second run.

## Examples

`POST /api/v1/learning-lectures`, for a lecture of 100 seconds. The last save was 10 seconds ago at position 40, with 40 seconds counted:

| New position | Added | Why |
|---|---|---|
| 50 | 10 | Normal speed |
| 60 | 20 | 2x speed |
| 95 | 20 | Skipped ahead, at most 2 × 10 seconds count |
| 20 | 0 | Went back |

```json
{ "lecture_id": 1, "watching_second": 50, "finished": false }
```

```json
{
  "status": "200",
  "message": "success",
  "data": { "finished": false, "watching_second": 50, "watched_second": 50 }
}
```

`POST /api/v1/learning-quizzes/5/attempts`:

```json
{
  "answers": [
    { "question_id": 7, "answer_ids": [21] },
    { "question_id": 8, "answer_ids": [25, 26] }
  ]
}
```

Not passed, so the correct answers are left out:

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "score": 50,
    "passed": false,
    "finished": false,
    "correct_count": 1,
    "question_count": 2,
    "questions": [
      { "question_id": 7, "correct": true },
      { "question_id": 8, "correct": false }
    ]
  }
}
```

Once the quiz is finished, each question also has `answers`, with the `id`, `correct` and `reason` of each answer.

`GET /api/v1/certificates/K7M2QX9RT4WB8HNC`:

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "code": "K7M2QX9RT4WB8HNC",
    "student_name": "Nguyen Van A",
    "course_title": "Spring Boot",
    "instructor_name": "Tran Thi B",
    "issued_at": "2027-01-15T10:30:00",
    "revoked": false
  }
}
```

## Notes for planning

- **Rules 1 and 44:** add the row with `insert ... on conflict do nothing`, then read it with `PESSIMISTIC_WRITE` before adding seconds.
- **Rules 4 to 6 and 21:** `course` cannot call `learning`. `LearningCourseServiceImpl.getCourseForLearning` should take the content from `CourseService`, then fill in the progress and hide the answers. `AnswerVM` is shared with the staff APIs, so students need a separate record.
- **Rule 5:** don't reuse `findMaxAccessTimeByEmailAndCourseSlug`. It looks for the latest activity in **all** courses, so it finds nothing when the student last used another course. Both of these queries should be removed.
- **Rule 7:** `countByCourseAndStudent` for quizzes and the total must both skip quizzes that are not gradable. The total can no longer come from `totalLectures`.
- **Rule 10:** set `enrolled_at` in both `createLearningCourseForStudent` and `OrderCompletedEventListener`.
- **Rule 24:** use `VietnamClock` for `access_time`. Old data uses the server's time, but the limit of 120 seconds keeps the difference small.
- **Load of saving progress:** each save only reads and writes a few rows by key or index. Redis or a queue is not needed yet. Measure with a load test before optimizing further.
- **Rule 31:** check when the student asks for the certificate, instead of issuing it when the last item is finished. This also covers an instructor deleting the last unfinished item.
- **Rules 39 and 43:** in `SecurityFilterChainConfig`, only `GET /api/v1/certificates/*` is public. The rest of `/api/v1/certificates` is for `ROLE_STUDENT`. `/api/v1/admin/**` is already for admins only.
- **Existing tests:** `CourseContentAccessTest` and `CourseDeletionTest` use `POST /learning-quizzes` and expect the correct answers on the learning screen, so they have to change.
- **Rule 11:** 5 tests enroll a student twice, which the database now refuses. 3 of them are only about that: `studentEnrolledTwiceHasAccess` and `studentEnrolledTwiceSavesProgressAndNotes` in `CourseContentAccessTest`, and `studentEnrolledTwiceCanWriteAndEdit` in `NoteAndReviewChangeTest`. Replace them with a test that the duplicate is refused. `peopleWithAccessCanReadTheDiscussion` in `DiscussionAccessTest` and `ownedCourseCannotBeAddedOrOrdered` in `OwnedCoursePurchaseTest` only need the second enrollment removed.
- **Rule 49:** the client creates a lecture without a video first, then adds the video with an update. The first step must keep working with a `duration` of 0.
- **Tests:** run only the affected tests and `ModulithStructureTest` while working, and all tests once before the pull request. CI does not run tests on pull requests to `dev`.

## Done when

### A. Progress and notes

- [ ] Saving lecture progress 10 times leaves one row. Opening the learning screen again shows the right `watching_second` and `finished`.
- [ ] After using course 1, then course 2, course 1 opens at its own last item. If that item was deleted, it opens at the last one that is still visible.
- [ ] Finished lectures and quizzes stay finished in every case of rule 2.
- [ ] The percentage is right with a quiz without questions, after adding an item and after deleting one.
- [ ] My courses are in the order of rule 9, with `enrolled_at` for free and for bought courses.
- [ ] A note that is empty, only spaces, null or 501 characters long, and a negative `second`, return `bad_request` on create and update. 500 characters are saved.
- [ ] Editing a note does not change the order. Notes of a deleted lecture still have `lecture_title`.

### B. Quizzes

- [ ] 4 of 5 correct passes, and 3 of 5 does not. 79% does not pass.
- [ ] A multiple choice question with a correct answer missing, or a wrong one added, is wrong. An unanswered question is wrong.
- [ ] Questions without a correct answer do not change the score.
- [ ] Until the student has finished the quiz, `correct` and `reason` are not on the learning screen or in the result. Afterwards they are. The course owner and admins always see them.
- [ ] Each error of rules 22 and 23 returns its code, and no attempt is stored.
- [ ] `best_score` is the highest score, not the last one.

### C. Videos

- [ ] The four cases in the example table add the right number of seconds.
- [ ] One request with the last position and `finished: true` does not finish the lecture.
- [ ] Closing the page at second 10, then opening it the next day and skipping to second 500, adds only 120 seconds.
- [ ] 90% finishes the lecture, and 89% does not.
- [ ] A lecture without a video is finished by `finished: true`.
- [ ] A `watching_second` of -1 returns `bad_request`. A value above `duration` is stored as `duration`.
- [ ] Creating or updating a lecture with a video and a `duration` of 0 returns `bad_request`. Without a video it is saved.

### D. Certificates

- [ ] A student who finished every item gets one. Asking again returns the same code.
- [ ] Each case of rule 31 returns its code, in the given order.
- [ ] The instructor adds an item after the certificate was issued: it can still be viewed and stays `ISSUED`. Deleting the last unfinished item changes the status to `READY`.
- [ ] Renaming the student, course or instructor does not change the certificate.
- [ ] The verification link works without logging in, and has no email, id or reason for revoking.
- [ ] After revoking, the link shows `revoked: true` and the student cannot get it again. Revoking twice keeps the first details.
- [ ] Permissions follow rule 43.

### General

- [ ] Rules 44 to 48 hold with requests at the same time on PostgreSQL.
- [ ] Running the script twice gives the same result on an old database, and a new database has all constraints.
- [ ] `.\mvnw.cmd test` passes, including `ModulithStructureTest`.

## Effect on what exists

- **The client must be released together with the server,** because the old quiz API is removed and the learning screen no longer has the correct answers.
- **The instructor's lecture form** starts `duration` at 0, so an instructor who adds a video has to fill it in. It would be better to read it from the video file.
- **The learning page** should send the position every 30 seconds while the video plays, and when it starts, pauses, skips, ends or the student leaves the page. It sends nothing while the video is paused. For a finished lecture it only sends on pause or leaving, to save the position. If it sends less often than every 60 seconds at 2x speed, some watched time is not counted.
- **Server load:** requests per second are about the number of people watching divided by 30. For example, 1,000 people watching at once make about 33 requests per second.
- **The quiz page** has to send the answers to the server and show the result.
- **The client needs** a button to get the certificate, a page with my certificates and a public verification page. Admins need a button to revoke.
- **Existing students:** their percentage can go down, because quizzes have to be taken again. Tell them in advance.
- **Lectures being watched during the deployment** start with a `watched_second` of 0, so students may have to watch part of them again.

## Settled questions

thuan approved the spec with all 4 proposals.

1. **Is a quiz passed at 80%, with unlimited attempts?** Yes (rules 18 and 19).
2. **Does a failed attempt only show which questions were wrong, not the correct answers?** Yes (rule 20).
3. **Does a course without a quiz have no certificate?** Yes. Otherwise the certificate would depend only on watched time.
4. **Do existing students have to take quizzes again, while finished lectures are kept?** Yes.
5. **Can a lecture have a video and a `duration` of 0?** No, saving it is refused (rule 49). Decided on 2026-12-27, after the approval.
6. **Is the client part of this work?** No, only `elearning_api`. Decided on 2026-12-27.

## Known risks, not covered

- **Guessing answers:** with unlimited attempts and knowing which questions were wrong, a student can keep trying until they pass.
- **Watching the same part again still adds seconds.** The server does not know which parts were watched. A student can also start a video and walk away.
- **`duration` is entered by the instructor.** If it is more than 10% longer than the real video, students cannot finish the lecture. An existing lecture with 0 can still be finished by students themselves until it is edited (rule 49).
- **A quiz edited after a student passed it** does not have to be taken again, even with different questions.
- **The name on the certificate is entered by the student,** and is not checked against any document.
- **Lectures finished earlier** were reported by the client, so certificates of existing students say less about the videos.
- **A certificate revoked by mistake** can be restored only in the database.
