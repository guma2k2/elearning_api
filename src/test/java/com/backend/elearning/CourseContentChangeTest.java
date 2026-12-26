package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Answer;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.Question;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks who can change a course and its content. */
class CourseContentChangeTest extends CourseApiTest {

    private static final String COURSES = "/api/v1/admin/courses/";
    private static final String SECTIONS = "/api/v1/admin/sections/";
    private static final String LECTURES = "/api/v1/admin/lectures/";
    private static final String QUIZZES = "/api/v1/admin/quizzes/";
    private static final String QUESTIONS = "/api/v1/admin/questions/";

    private record Change(HttpMethod method, String path, String body) {}

    @ParameterizedTest
    @ValueSource(strings = {"INSTRUCTOR", "ADMIN"})
    void ownerAndAdminCanChangeEverything(String role) throws Exception {
        RequestPostProcessor staff = as(role.equals("ADMIN") ? "admin" : owner, role);

        Long newSection = create(SECTIONS, sectionBody(courseId), staff);
        expectStatus("200", new Change(HttpMethod.PUT, SECTIONS + newSection, sectionBody(courseId)), staff);
        Long newLecture = create(LECTURES, itemBody(newSection), staff);
        expectStatus("200", new Change(HttpMethod.PUT, LECTURES + newLecture, itemBody(newSection)), staff);
        Long newQuiz = create(QUIZZES, itemBody(newSection), staff);
        expectStatus("200", new Change(HttpMethod.PUT, QUIZZES + newQuiz, itemBody(newSection)), staff);
        create(QUESTIONS, questionBody(quizId, null), staff);
        expectStatus(
                "200",
                new Change(HttpMethod.PUT, QUESTIONS + questionId, questionBody(quizId, answerOf(questionId))),
                staff);
        assertThat(content()).contains("Changed answer");

        expectStatus("204", new Change(HttpMethod.DELETE, LECTURES + newLecture, ""), staff);
        expectStatus("204", new Change(HttpMethod.DELETE, QUIZZES + newQuiz, ""), staff);
        expectStatus("204", new Change(HttpMethod.DELETE, SECTIONS + newSection, ""), staff);
        expectStatus("200", new Change(HttpMethod.PUT, COURSES + courseId, courseBody()), staff);
        assertThat(ownerOf(courseId)).isEqualTo(owner);
    }

    @ParameterizedTest
    @ValueSource(strings = {"INSTRUCTOR", "ADMIN"})
    void ownerAndAdminCanDeleteAnEmptyCourse(String role) throws Exception {
        transaction.executeWithoutResult(_ -> {
            entityManager
                    .createQuery("delete from LearningCourse lc where lc.course.id = :id")
                    .setParameter("id", courseId)
                    .executeUpdate();
            entityManager.find(Course.class, courseId).getSections().clear();
            entityManager
                    .createQuery("delete from Answer a where a.question.id = :id")
                    .setParameter("id", questionId)
                    .executeUpdate();
            entityManager
                    .createQuery("delete from Question q where q.id = :id")
                    .setParameter("id", questionId)
                    .executeUpdate();
        });

        expectStatus(
                "204",
                new Change(HttpMethod.DELETE, COURSES + courseId, ""),
                as(role.equals("ADMIN") ? "admin" : owner, role));
    }

    @Test
    void everyoneElseChangesNothing() throws Exception {
        String before = content();

        for (Change change : allChanges(sectionBody(courseId), itemBody(sectionId), quizId)) {
            expectError(send(change, as(otherInstructor, "INSTRUCTOR")), "403", ErrorCode.UNAUTHORIZED);
            expectError(send(change, as(enrolledStudent, "STUDENT")), "403", ErrorCode.UNAUTHORIZED);
            expectError(send(change, anonymous()), "401", ErrorCode.UNAUTHENTICATED);
            assertThat(content()).as(change.toString()).isEqualTo(before);
        }
    }

    @Test
    void nobodyCanEditACourseUnderReviewAndOthersDoNotLearnThatItIs() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.UNDER_REVIEW));
        String before = content();

        for (Change change : allChanges(sectionBody(courseId), itemBody(sectionId), quizId)) {
            for (RequestPostProcessor staff : List.of(as(owner, "INSTRUCTOR"), as("admin", "ADMIN"))) {
                expectError(send(change, staff), "400", ErrorCode.COURSE_UNDER_REVIEW);
            }
            expectError(send(change, as(otherInstructor, "INSTRUCTOR")), "403", ErrorCode.UNAUTHORIZED);
            assertThat(content()).as(change.toString()).isEqualTo(before);
        }

        send(new Change(HttpMethod.POST, COURSES + courseId + "/unpublish", ""), as(owner, "INSTRUCTOR"))
                .andExpect(jsonPath("$.status").value("204"));
        expectStatus("200", new Change(HttpMethod.PUT, COURSES + courseId, courseBody()), as(owner, "INSTRUCTOR"));
    }

    @ParameterizedTest
    @EnumSource(value = CourseStatus.class, names = "UNDER_REVIEW", mode = EnumSource.Mode.EXCLUDE)
    void everyEditKeepsTheStatusAndMovesTheEditTime(CourseStatus status) throws Exception {
        RequestPostProcessor staff = as(owner, "INSTRUCTOR");
        updateCourse(course -> course.setStatus(status));
        Long emptySection = create(SECTIONS, sectionBody(courseId), staff);
        Long unusedLecture = create(LECTURES, itemBody(emptySection), staff);
        Long emptyQuiz = create(QUIZZES, itemBody(emptySection), staff);

        for (Change change : List.of(
                new Change(HttpMethod.PUT, COURSES + courseId, courseBody()),
                new Change(HttpMethod.POST, SECTIONS, sectionBody(courseId)),
                new Change(HttpMethod.PUT, SECTIONS + sectionId, sectionBody(courseId)),
                new Change(HttpMethod.POST, LECTURES, itemBody(sectionId)),
                new Change(HttpMethod.PUT, LECTURES + lectureId, itemBody(sectionId)),
                new Change(HttpMethod.DELETE, LECTURES + unusedLecture, ""),
                new Change(HttpMethod.POST, QUIZZES, itemBody(sectionId)),
                new Change(HttpMethod.PUT, QUIZZES + quizId, itemBody(sectionId)),
                new Change(HttpMethod.DELETE, QUIZZES + emptyQuiz, ""),
                new Change(HttpMethod.DELETE, SECTIONS + emptySection, ""),
                new Change(HttpMethod.POST, QUESTIONS, questionBody(quizId, null)),
                new Change(HttpMethod.PUT, QUESTIONS + questionId, questionBody(quizId, answerOf(questionId))),
                new Change(HttpMethod.DELETE, QUESTIONS + questionId + "/answers/" + saveWrongAnswer(), ""),
                new Change(HttpMethod.DELETE, QUESTIONS + questionId, ""))) {
            LocalDateTime before = savedCourse().getContentUpdatedAt();
            expectStatus(change.method() == HttpMethod.DELETE ? "204" : "200", change, staff);
            assertThat(savedCourse().getStatus()).as(change.toString()).isEqualTo(status);
            assertThat(savedCourse().getContentUpdatedAt())
                    .as(change.toString())
                    .isAfter(before);
        }
    }

    @Test
    void idsOfOnesOwnCourseGiveNoAccessToAnotherCourse() throws Exception {
        Long targetCourse = courseId;
        Long targetSection = sectionId;
        Long targetLecture = lectureId;
        Long targetQuiz = quizId;
        Long targetQuestion = questionId;
        createCourse();
        String ownSection = sectionBody(courseId);
        String ownItem = itemBody(sectionId);
        String before = content();

        for (Change change : List.of(
                new Change(HttpMethod.PUT, COURSES + targetCourse, courseBody()),
                new Change(HttpMethod.PUT, SECTIONS + targetSection, ownSection),
                new Change(HttpMethod.PUT, LECTURES + targetLecture, ownItem),
                new Change(HttpMethod.PUT, QUIZZES + targetQuiz, ownItem),
                new Change(HttpMethod.PUT, QUESTIONS + targetQuestion, questionBody(quizId, null)))) {
            expectError(send(change, as(owner, "INSTRUCTOR")), "403", ErrorCode.UNAUTHORIZED);
            assertThat(content()).as(change.toString()).isEqualTo(before);
        }
    }

    @Test
    void answerOfAnotherQuestionCannotBeChanged() throws Exception {
        Long otherAnswer = answerOf(questionId);
        createCourse();
        Long ownAnswer = answerOf(questionId);
        String before = content();
        String body = """
                {"title": "Changed", "type": "SINGLE_CHOICE", "quiz_id": %d, "answers": [
                    {"id": %d, "answer_text": "Changed answer", "correct": false},
                    {"id": %d, "answer_text": "Changed answer", "correct": false}]}""".formatted(quizId, ownAnswer, otherAnswer);

        for (RequestPostProcessor staff : List.of(as(owner, "INSTRUCTOR"), as("admin", "ADMIN"))) {
            expectError(
                    send(new Change(HttpMethod.PUT, QUESTIONS + questionId, body), staff),
                    "400",
                    ErrorCode.ANSWER_NOT_FOUND);
            assertThat(content()).isEqualTo(before);
        }
    }

    @Test
    void anyInstructorCanCreateACourseAndOwnsIt() throws Exception {
        Long newCourse = create(COURSES, courseBody(), as(otherInstructor, "INSTRUCTOR"));

        assertThat(ownerOf(newCourse)).isEqualTo(otherInstructor);
        create(SECTIONS, sectionBody(newCourse), as(otherInstructor, "INSTRUCTOR"));
    }

    @Test
    void unknownIdsAreReported() throws Exception {
        RequestPostProcessor admin = as("admin", "ADMIN");
        expectError(
                send(new Change(HttpMethod.PUT, COURSES + UNKNOWN_ID, courseBody()), admin),
                "400",
                ErrorCode.COURSE_NOT_FOUND);
        expectError(
                send(new Change(HttpMethod.PUT, COURSES + UNKNOWN_ID + "/status", """
                        {"status": "PUBLISHED"}"""), admin),
                "400",
                ErrorCode.COURSE_NOT_FOUND);
        expectError(
                send(new Change(HttpMethod.PUT, LECTURES + UNKNOWN_ID, itemBody(sectionId)), admin),
                "400",
                ErrorCode.LECTURE_NOT_FOUND);
        expectStatus("204", new Change(HttpMethod.DELETE, LECTURES + UNKNOWN_ID, ""), admin);
    }

    private Course savedCourse() {
        return entityManager.find(Course.class, courseId);
    }

    private List<Change> allChanges(String section, String item, Long quiz) {
        return List.of(
                new Change(HttpMethod.PUT, COURSES + courseId, courseBody()),
                new Change(HttpMethod.DELETE, COURSES + courseId, ""),
                new Change(HttpMethod.POST, SECTIONS, section),
                new Change(HttpMethod.PUT, SECTIONS + sectionId, section),
                new Change(HttpMethod.DELETE, SECTIONS + sectionId, ""),
                new Change(HttpMethod.POST, LECTURES, item),
                new Change(HttpMethod.PUT, LECTURES + lectureId, item),
                new Change(HttpMethod.DELETE, LECTURES + lectureId, ""),
                new Change(HttpMethod.POST, QUIZZES, item),
                new Change(HttpMethod.PUT, QUIZZES + quizId, item),
                new Change(HttpMethod.DELETE, QUIZZES + quizId, ""),
                new Change(HttpMethod.POST, QUESTIONS, questionBody(quiz, null)),
                new Change(HttpMethod.PUT, QUESTIONS + questionId, questionBody(quiz, null)),
                new Change(HttpMethod.DELETE, QUESTIONS + questionId, ""),
                new Change(HttpMethod.DELETE, QUESTIONS + questionId + "/answers/" + answerOf(questionId), ""));
    }

    private ResultActions send(Change change, RequestPostProcessor caller) throws Exception {
        String path = change.path().endsWith("/")
                ? change.path().substring(0, change.path().length() - 1)
                : change.path();
        return mockMvc.perform(request(change.method(), path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(change.body())
                .with(caller));
    }

    private ResultActions expectStatus(String status, Change change, RequestPostProcessor caller) throws Exception {
        return send(change, caller).andExpect(jsonPath("$.status").value(status));
    }

    private Long create(String path, String body, RequestPostProcessor caller) throws Exception {
        String response = expectStatus("200", new Change(HttpMethod.POST, path, body), caller)
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.<Number>read(response, "$.data.id").longValue();
    }

    private String courseBody() {
        return transaction.execute(_ -> {
            Course course = entityManager.find(Course.class, courseId);
            return """
                    {"title": "Changed %s", "free": false, "price": 100, "image": "", "category_id": %d}""".formatted(course.getTitle(), course.getCategory().getId());
        });
    }

    private static String sectionBody(Long courseId) {
        return """
                {"title": "Changed", "number": 2, "objective": "Changed", "course_id": %d}""".formatted(courseId);
    }

    /** Fits lectures and quizzes. With a video, because the course is on sale. */
    private static String itemBody(Long sectionId) {
        return """
                {"title": "Changed", "number": 2, "duration": 60, "video": "video", "section_id": %d}""".formatted(sectionId);
    }

    private static String questionBody(Long quizId, Long answerId) {
        return """
                {"title": "Changed", "type": "SINGLE_CHOICE", "quiz_id": %d, "answers": [
                    {"id": %d, "answer_text": "Changed answer", "correct": true}]}""".formatted(quizId, answerId);
    }

    private Long answerOf(Long questionId) {
        return entityManager
                .createQuery("select a.id from Answer a where a.question.id = :id", Long.class)
                .setParameter("id", questionId)
                .getSingleResult();
    }

    private Long saveWrongAnswer() {
        return transaction.execute(_ -> {
            Answer answer = Answer.builder()
                    .answerText("Wrong")
                    .question(entityManager.getReference(Question.class, questionId))
                    .build();
            entityManager.persist(answer);
            return answer.getId();
        });
    }

    private String ownerOf(Long courseId) {
        return entityManager
                .createQuery("select c.user.email from Course c where c.id = :id", String.class)
                .setParameter("id", courseId)
                .getSingleResult();
    }

    /** Every row of all course content, to show that a refused request changed nothing. */
    private String content() {
        StringBuilder rows = new StringBuilder();
        for (String table : CONTENT_TABLES) {
            rows.append(entityManager
                    .createNativeQuery("select string_agg(t\\:\\:text, '|' order by id) from %s t".formatted(table))
                    .getSingleResult());
        }
        return rows.toString();
    }
}
