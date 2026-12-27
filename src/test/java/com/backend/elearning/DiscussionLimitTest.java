package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks with the real limits how many questions and answers a student can post (spec 016, part D). */
@Import(RedisTestConfig.class)
// Requests are not counted when Redis is too slow, so a slow first connection must not fail these tests.
@TestPropertySource(properties = "spring.data.redis.timeout=10s")
class DiscussionLimitTest extends DiscussionApiTest {

    private static final int QUESTION_LIMIT = 10;
    private static final int ANSWER_LIMIT = 30;

    private RequestPostProcessor student;
    private Long question;

    @BeforeEach
    void askAQuestion() {
        student = as(enrolledStudent, "STUDENT");
        question = saveQuestion(enrolledStudent);
    }

    @Test
    void questionsAreLimitedForEachStudentAcrossCourses() throws Exception {
        String author = enrolledStudent;
        String other = otherStudent;
        transaction.executeWithoutResult(_ -> enroll(other));
        Long firstLecture = lectureId;
        post(QUESTION_LIMIT - 1, () -> ask(firstLecture, student));

        createCourse();
        transaction.executeWithoutResult(_ -> enroll(author));
        post(1, () -> ask(lectureId, student));

        expectLimitReached(ask(lectureId, student));
        expectLimitReached(ask(firstLecture, student));
        assertThat(discussion()).containsExactly("Changed");
        expectStatus("200", answer(question, student));
        expectStatus("200", ask(firstLecture, as(other, "STUDENT")));
    }

    @Test
    void answersAreLimitedForStudentsOnly() throws Exception {
        post(ANSWER_LIMIT, () -> answer(question, student));

        expectLimitReached(answer(question, student));
        assertThat(discussion()).hasSize(1 + ANSWER_LIMIT);
        expectStatus("200", ask(lectureId, student));
        post(
                ANSWER_LIMIT + 1,
                () -> send(HttpMethod.POST, STAFF_ANSWERS, answerBody(question), as(owner, "INSTRUCTOR")));
    }

    @Test
    void refusedRequestsEditsAndDeletionsAreNotCounted() throws Exception {
        String author = enrolledStudent;
        Long ownLecture = lectureId;
        Long ownQuestion = question;
        createCourse();
        Long foreignLecture = lectureId;
        Long foreignQuestion = saveQuestion(enrolledStudent);
        Long unanswered = saveQuestion(author);

        for (int i = 0; i < 2; i++) {
            expectError(
                    send(
                            HttpMethod.POST,
                            QUESTIONS,
                            "{\"title\": \"\", \"lecture_id\": %d}".formatted(ownLecture),
                            student),
                    "400",
                    ErrorCode.BAD_REQUEST);
            expectError(ask(UNKNOWN_ID, student), "400", ErrorCode.LECTURE_NOT_FOUND);
            expectError(ask(foreignLecture, student), "403", ErrorCode.COURSE_NOT_ENROLLED);
            expectError(
                    send(
                            HttpMethod.POST,
                            STUDENT_ANSWERS,
                            "{\"content\": \"\", \"question_lecture_id\": %d}".formatted(ownQuestion),
                            student),
                    "400",
                    ErrorCode.BAD_REQUEST);
            expectError(answer(UNKNOWN_ID, student), "400", ErrorCode.QUESTION_LECTURE_NOT_FOUND);
            expectError(answer(foreignQuestion, student), "403", ErrorCode.COURSE_NOT_ENROLLED);
            Long ownAnswer = saveStudentAnswer(ownQuestion, author);
            expectStatus("200", send(HttpMethod.PUT, QUESTIONS + "/" + ownQuestion, questionBody(ownLecture), student));
            expectStatus(
                    "200", send(HttpMethod.PUT, STUDENT_ANSWERS + "/" + ownAnswer, answerBody(ownQuestion), student));
            expectStatus("204", send(HttpMethod.DELETE, STUDENT_ANSWERS + "/" + ownAnswer, "", student));
        }
        expectStatus("204", send(HttpMethod.DELETE, QUESTIONS + "/" + unanswered, "", student));

        post(QUESTION_LIMIT, () -> ask(ownLecture, student));
        expectLimitReached(ask(ownLecture, student));
        post(ANSWER_LIMIT, () -> answer(ownQuestion, student));
        expectLimitReached(answer(ownQuestion, student));
    }

    private ResultActions ask(Long lecture, RequestPostProcessor caller) throws Exception {
        return send(HttpMethod.POST, QUESTIONS, questionBody(lecture), caller);
    }

    private ResultActions answer(Long questionLectureId, RequestPostProcessor caller) throws Exception {
        return send(HttpMethod.POST, STUDENT_ANSWERS, answerBody(questionLectureId), caller);
    }

    private static void post(int times, Callable<ResultActions> request) throws Exception {
        for (int i = 0; i < times; i++) {
            expectStatus("200", request.call());
        }
    }

    private void expectLimitReached(ResultActions result) throws Exception {
        expectError(result, "429", ErrorCode.TOO_MANY_REQUESTS);
        result.andExpect(jsonPath("$.message").value(matchesPattern(".*\\d+.*")));
    }
}
