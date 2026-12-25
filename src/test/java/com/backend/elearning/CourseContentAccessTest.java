package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.learning.model.LearningLecture;
import com.backend.elearning.learning.model.LearningQuiz;
import com.backend.elearning.learning.model.Note;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks who can see course content, and who can save progress and notes. */
class CourseContentAccessTest extends CourseApiTest {

    private static final String PUBLIC_COURSE = "/api/v1/courses/{id}";
    private static final String STAFF_COURSE = "/api/v1/admin/courses/{id}";
    private static final String STAFF_SECTION = "/api/v1/admin/sections/{id}";
    private static final String STAFF_QUESTION = "/api/v1/admin/questions/{id}";
    private static final String LEARN = "/api/v1/courses/{slug}/learn";
    private static final String LECTURE_PROGRESS = "/api/v1/learning-lectures";
    private static final String QUIZ_PROGRESS = "/api/v1/learning-quizzes";
    private static final String NOTES = "/api/v1/notes";
    private static final String ITEMS = "$.data.sections[0].curriculums";

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void publicCourseShowsOnlyTheOutlineToEveryone(boolean free) throws Exception {
        updateCourse(course -> course.setFree(free));

        for (RequestPostProcessor caller :
                List.of(anonymous(), as(enrolledStudent, "STUDENT"), as(owner, "INSTRUCTOR"), as("admin", "ADMIN"))) {
            ResultActions result = mockMvc.perform(get(PUBLIC_COURSE, courseId).with(caller))
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(content().string(not(containsString("secret-"))));
            for (String field : List.of(
                    "video_id", "lecture_details", "questions", "answers", "answer_text", "correct", "reason")) {
                result.andExpect(jsonPath("$..curriculums.." + field).doesNotExist());
            }
            result.andExpect(jsonPath("$.data.total_lecture_course").value(2))
                    .andExpect(jsonPath("$.data.total_duration_course").value("2 phút 5 giây"))
                    .andExpect(jsonPath("$.data.sections[0].title").value("Introduction"))
                    .andExpect(jsonPath("$.data.sections[0].objective").value("Basics"))
                    .andExpect(jsonPath(ITEMS + ".length()").value(2))
                    .andExpect(jsonPath(ITEMS + "[0].id").isNumber())
                    .andExpect(jsonPath(ITEMS + "[0].type").value("lecture"))
                    .andExpect(jsonPath(ITEMS + "[0].title").value("First lecture"))
                    .andExpect(jsonPath(ITEMS + "[0].number").value(1.1))
                    .andExpect(jsonPath(ITEMS + "[0].duration").value(125.0))
                    .andExpect(jsonPath(ITEMS + "[0].formatted_duration").value("02:05"))
                    .andExpect(jsonPath(ITEMS + "[0].updated_at").isNotEmpty())
                    .andExpect(jsonPath(ITEMS + "[1].type").value("quiz"))
                    .andExpect(jsonPath(ITEMS + "[1].title").value("First quiz"))
                    .andExpect(jsonPath(ITEMS + "[1].description").value("Short quiz"));
        }
    }

    @Test
    void ownerAndAdminGetTheFullCourseAndSection() throws Exception {
        for (RequestPostProcessor caller : List.of(as(owner, "INSTRUCTOR"), as("admin", "ADMIN"))) {
            expectFullContent(
                    mockMvc.perform(get(STAFF_COURSE, courseId).with(caller))
                            .andExpect(jsonPath("$.data.total_lecture_course").value(2))
                            .andExpect(jsonPath("$.data.total_duration_course").value("2 phút 5 giây"))
                            .andExpect(jsonPath("$.data.user").isNotEmpty()),
                    ITEMS);
            expectFullContent(mockMvc.perform(get(STAFF_SECTION, sectionId).with(caller)), "$.data.curriculums");
        }
    }

    @Test
    void ownerAndAdminGetTheQuestionWithItsAnswers() throws Exception {
        for (RequestPostProcessor caller : List.of(as(owner, "INSTRUCTOR"), as("admin", "ADMIN"))) {
            mockMvc.perform(get(STAFF_QUESTION, questionId).with(caller))
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.title").value("secret-question"))
                    .andExpect(jsonPath("$.data.answers[0].correct").value(true));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {STAFF_COURSE, STAFF_SECTION, STAFF_QUESTION})
    void everyoneElseIsRefusedStaffDetails(String path) throws Exception {
        for (RequestPostProcessor caller : List.of(as(otherInstructor, "INSTRUCTOR"), as(enrolledStudent, "STUDENT"))) {
            expectError(mockMvc.perform(get(path, idFor(path)).with(caller)), "403", ErrorCode.UNAUTHORIZED);
        }
        expectError(mockMvc.perform(get(path, idFor(path)).with(anonymous())), "401", ErrorCode.UNAUTHENTICATED);
    }

    @Test
    void unknownIdsAreReported() throws Exception {
        RequestPostProcessor admin = as("admin", "ADMIN");
        expectError(mockMvc.perform(get(PUBLIC_COURSE, UNKNOWN_ID)), "400", ErrorCode.COURSE_NOT_FOUND);
        expectError(mockMvc.perform(get(STAFF_COURSE, UNKNOWN_ID).with(admin)), "400", ErrorCode.COURSE_NOT_FOUND);
        expectError(mockMvc.perform(get(STAFF_SECTION, UNKNOWN_ID).with(admin)), "400", ErrorCode.SECTION_NOT_FOUND);
        expectError(mockMvc.perform(get(STAFF_QUESTION, UNKNOWN_ID).with(admin)), "400", ErrorCode.QUESTION_NOT_FOUND);
    }

    @Test
    void enrolledStudentOwnerAndAdminCanLearn() throws Exception {
        for (RequestPostProcessor caller :
                List.of(as(enrolledStudent, "STUDENT"), as(owner, "INSTRUCTOR"), as("admin", "ADMIN"))) {
            expectFullContent(learn(caller), "$.data.course.sections[0].curriculums")
                    .andExpect(jsonPath("$.data.section_id").value(sectionId))
                    .andExpect(jsonPath("$.data.curriculum_id").isNumber())
                    .andExpect(jsonPath("$.data.type").value("lecture"))
                    .andExpect(jsonPath("$.data.second_watched").value(0))
                    .andExpect(jsonPath("$.data.course.learning").value(true));
        }
    }

    @Test
    void othersCannotLearn() throws Exception {
        expectError(learn(as(otherStudent, "STUDENT")), "403", ErrorCode.COURSE_NOT_ENROLLED);
        expectError(learn(as(otherInstructor, "INSTRUCTOR")), "403", ErrorCode.UNAUTHORIZED);
        expectError(learn(anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        expectError(
                mockMvc.perform(get(LEARN, "unknown").with(as(enrolledStudent, "STUDENT"))),
                "400",
                ErrorCode.COURSE_NOT_FOUND);
    }

    @Test
    void enrollmentInAnotherCourseGivesNoAccess() throws Exception {
        String firstSlug = slug;
        String firstStudent = enrolledStudent;
        createCourse();

        expectError(learn(as(firstStudent, "STUDENT")), "403", ErrorCode.COURSE_NOT_ENROLLED);
        slug = firstSlug;
        expectFullContent(learn(as(firstStudent, "STUDENT")), "$.data.course.sections[0].curriculums");
    }

    @Test
    void freeCourseMustBeJoinedFirst() throws Exception {
        updateCourse(course -> course.setFree(true));
        RequestPostProcessor student = as(otherStudent, "STUDENT");
        expectError(learn(student), "403", ErrorCode.COURSE_NOT_ENROLLED);

        mockMvc.perform(post("/api/v1/learning-course")
                        .param("courseId", courseId.toString())
                        .with(student))
                .andExpect(jsonPath("$.status").value("204"));

        expectFullContent(learn(student), "$.data.course.sections[0].curriculums");
    }

    @ParameterizedTest
    @EnumSource(CourseStatus.class)
    void enrolledStudentKeepsAccessWhateverTheStatus(CourseStatus status) throws Exception {
        updateCourse(course -> course.setStatus(status));

        expectFullContent(learn(as(enrolledStudent, "STUDENT")), "$.data.course.sections[0].curriculums");
    }

    @Test
    void enrolledStudentKeepsAccessAfterAnEmailChange() throws Exception {
        String newEmail = "new-" + enrolledStudent;
        transaction.executeWithoutResult(_ -> entityManager
                .createQuery("update Student s set s.email = :newEmail where s.email = :oldEmail")
                .setParameter("newEmail", newEmail)
                .setParameter("oldEmail", enrolledStudent)
                .executeUpdate());

        expectFullContent(learn(as(newEmail, "STUDENT")), "$.data.course.sections[0].curriculums");
        expectError(learn(as(enrolledStudent, "STUDENT")), "403", ErrorCode.COURSE_NOT_ENROLLED);
    }

    @Test
    void studentEnrolledTwiceHasAccess() throws Exception {
        transaction.executeWithoutResult(_ -> enroll(enrolledStudent));

        expectFullContent(learn(as(enrolledStudent, "STUDENT")), "$.data.course.sections[0].curriculums");
        mockMvc.perform(post("/api/v1/learning-course")
                        .param("courseId", courseId.toString())
                        .with(as(enrolledStudent, "STUDENT")))
                .andExpect(jsonPath("$.status").value("204"));
    }

    @Test
    void accessStartsOnceTheEnrollmentIsSaved() throws Exception {
        RequestPostProcessor student = as(otherStudent, "STUDENT");
        expectError(sendDuringEnrollment(otherStudent, () -> learn(student)), "403", ErrorCode.COURSE_NOT_ENROLLED);

        expectFullContent(learn(student), "$.data.course.sections[0].curriculums");
    }

    @Test
    void learningStartsAtTheFirstItem_whenTheFirstSectionIsEmpty() throws Exception {
        addSection(0.5f);

        learn(as(owner, "INSTRUCTOR"))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.course.sections.length()").value(2))
                .andExpect(jsonPath("$.data.section_id").value(sectionId))
                .andExpect(jsonPath("$.data.curriculum_id").isNumber())
                .andExpect(jsonPath("$.data.type").value("lecture"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void courseWithoutItemsCanBeOpened(boolean withEmptySection) throws Exception {
        updateCourse(course -> course.getSections().clear());
        if (withEmptySection) {
            addSection(1);
        }

        learn(as(owner, "INSTRUCTOR"))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.course.id").value(courseId))
                .andExpect(jsonPath("$.data.section_id").value(nullValue()))
                .andExpect(jsonPath("$.data.curriculum_id").value(nullValue()))
                .andExpect(jsonPath("$.data.type").value(nullValue()));
    }

    @ParameterizedTest
    @EnumSource(CourseStatus.class)
    void enrolledStudentSavesProgressAndNotesWhateverTheStatus(CourseStatus status) throws Exception {
        updateCourse(course -> course.setStatus(status));

        expectAllSaved(enrolledStudent);

        assertThat(savedRecords(enrolledStudent)).isEqualTo(3);
    }

    @Test
    void studentEnrolledTwiceSavesProgressAndNotes() throws Exception {
        transaction.executeWithoutResult(_ -> enroll(enrolledStudent));

        expectAllSaved(enrolledStudent);

        assertThat(savedRecords(enrolledStudent)).isEqualTo(3);
    }

    @Test
    void studentWithoutEnrollmentSavesNothing() throws Exception {
        String studentOfAnotherCourse = enrolledStudent;
        createCourse();

        for (String student : List.of(otherStudent, studentOfAnotherCourse)) {
            expectError(
                    save(LECTURE_PROGRESS, lectureProgress(lectureId), student), "403", ErrorCode.COURSE_NOT_ENROLLED);
            expectError(save(QUIZ_PROGRESS, quizProgress(quizId), student), "403", ErrorCode.COURSE_NOT_ENROLLED);
            expectError(save(NOTES, note(lectureId), student), "403", ErrorCode.COURSE_NOT_ENROLLED);

            assertThat(savedRecords(student)).isZero();
        }
    }

    @Test
    void earlierProgressWithoutEnrollmentCannotBeUpdated() throws Exception {
        LocalDateTime earlier = LocalDateTime.of(2026, 1, 1, 0, 0);
        transaction.executeWithoutResult(_ -> {
            Student student = findStudent(otherStudent);
            entityManager.persist(LearningLecture.builder()
                    .student(student)
                    .lecture(entityManager.getReference(Lecture.class, lectureId))
                    .watchingSecond(10)
                    .finished(true)
                    .accessTime(earlier)
                    .build());
            entityManager.persist(LearningQuiz.builder()
                    .student(student)
                    .quiz(entityManager.getReference(Quiz.class, quizId))
                    .finished(true)
                    .accessTime(earlier)
                    .build());
        });

        expectError(
                save(LECTURE_PROGRESS, lectureProgress(lectureId), otherStudent), "403", ErrorCode.COURSE_NOT_ENROLLED);
        expectError(save(QUIZ_PROGRESS, quizProgress(quizId), otherStudent), "403", ErrorCode.COURSE_NOT_ENROLLED);

        assertThat(savedRecords(otherStudent)).isEqualTo(2);
        for (String record : List.of("LearningLecture", "LearningQuiz")) {
            assertThat(entityManager
                            .createQuery(
                                    "select r.accessTime from " + record + " r where r.student.email = :email",
                                    LocalDateTime.class)
                            .setParameter("email", otherStudent)
                            .getSingleResult())
                    .isEqualTo(earlier);
        }
    }

    @Test
    void ownNotesCanBeReadAndDeletedWithoutEnrollment() throws Exception {
        RequestPostProcessor student = as(otherStudent, "STUDENT");
        Long noteId = transaction.execute(_ -> {
            Note note = Note.builder()
                    .student(findStudent(otherStudent))
                    .lecture(entityManager.getReference(Lecture.class, lectureId))
                    .content("Before")
                    .build();
            entityManager.persist(note);
            return note.getId();
        });

        mockMvc.perform(get(NOTES + "/course/{id}", courseId).with(student))
                .andExpect(jsonPath("$.data[0].content").value("Before"));
        mockMvc.perform(delete(NOTES + "/{id}", noteId).with(student))
                .andExpect(jsonPath("$.status").value("204"));

        assertThat(savedRecords(otherStudent)).isZero();
    }

    @Test
    void unknownLectureOrQuizIsReported() throws Exception {
        expectError(
                save(LECTURE_PROGRESS, lectureProgress(UNKNOWN_ID), enrolledStudent),
                "400",
                ErrorCode.LECTURE_NOT_FOUND);
        expectError(save(NOTES, note(UNKNOWN_ID), enrolledStudent), "400", ErrorCode.LECTURE_NOT_FOUND);
        expectError(save(QUIZ_PROGRESS, quizProgress(UNKNOWN_ID), enrolledStudent), "400", ErrorCode.QUIZ_NOT_FOUND);
    }

    private void expectAllSaved(String student) throws Exception {
        save(LECTURE_PROGRESS, lectureProgress(lectureId), student)
                .andExpect(jsonPath("$.status").value("204"));
        save(QUIZ_PROGRESS, quizProgress(quizId), student)
                .andExpect(jsonPath("$.status").value("204"));
        save(NOTES, note(lectureId), student)
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.content").value("My note"));
    }

    private ResultActions save(String path, String body, String student) throws Exception {
        return mockMvc.perform(
                post(path).contentType(MediaType.APPLICATION_JSON).content(body).with(as(student, "STUDENT")));
    }

    private static String lectureProgress(Long lectureId) {
        return """
                {"lecture_id": %d, "watching_second": 60, "finished": true}""".formatted(lectureId);
    }

    private static String quizProgress(Long quizId) {
        return """
                {"quiz_id": %d, "finished": true}""".formatted(quizId);
    }

    private static String note(Long lectureId) {
        return """
                {"lecture_id": %d, "content": "My note", "second": 5}""".formatted(lectureId);
    }

    /** Counts the student's lecture progress, quiz progress and notes. */
    private long savedRecords(String student) {
        return Stream.of("LearningLecture", "LearningQuiz", "Note")
                .mapToLong(record -> entityManager
                        .createQuery("select count(r) from " + record + " r where r.student.email = :email", Long.class)
                        .setParameter("email", student)
                        .getSingleResult())
                .sum();
    }

    private ResultActions learn(RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(get(LEARN, slug).with(caller));
    }

    private void addSection(float number) {
        transaction.executeWithoutResult(_ -> entityManager.persist(Section.builder()
                .title("Empty")
                .number(number)
                .course(entityManager.getReference(Course.class, courseId))
                .build()));
    }

    private Long idFor(String path) {
        return switch (path) {
            case STAFF_COURSE -> courseId;
            case STAFF_SECTION -> sectionId;
            default -> questionId;
        };
    }

    private ResultActions expectFullContent(ResultActions result, String items) throws Exception {
        return result.andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath(items + "[0].video_id").value("secret-video"))
                .andExpect(jsonPath(items + "[0].lecture_details").value("secret-details"))
                .andExpect(jsonPath(items + "[0].formatted_duration").value("02:05"))
                .andExpect(jsonPath(items + "[0].finished").value(false))
                .andExpect(jsonPath(items + "[0].watching_second").value(0))
                .andExpect(jsonPath(items + "[1].questions[0].title").value("secret-question"))
                .andExpect(jsonPath(items + "[1].questions[0].answers[0].answer_text")
                        .value("secret-answer"))
                .andExpect(
                        jsonPath(items + "[1].questions[0].answers[0].reason").value("secret-reason"))
                .andExpect(
                        jsonPath(items + "[1].questions[0].answers[0].correct").value(true));
    }
}
