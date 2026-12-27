package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.course.model.CourseStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.test.web.servlet.ResultActions;

/** Requests at the same time on PostgreSQL (spec 014, rules 44 to 48). */
class LearningConcurrencyTest extends LearningApiTest {

    private static final int REQUESTS = 6;
    private static final int ROUNDS = 5;

    @RepeatedTest(ROUNDS)
    void progressIsSavedInOneRowAndCountedOnce() throws Exception {
        assertThat(sendTogether(() -> saveLecture(lectureId, 40, false))).containsOnly("200");
        assertThat(count("learning_lecture")).isEqualTo(1);
        assertThat(watched()).isZero();

        passSeconds(30);

        assertThat(sendTogether(() -> saveLecture(lectureId, 70, false))).containsOnly("200");
        assertThat(count("learning_lecture")).isEqualTo(1);
        assertThat(watched()).isEqualTo(30);
    }

    private int watched() {
        return jdbcTemplate.queryForObject(
                "select watched_second from learning_lecture where student_id = ?", Integer.class, studentId());
    }

    @RepeatedTest(ROUNDS)
    void everyAttemptIsStoredAndOneThatPassesIsEnough() throws Exception {
        List<Callable<ResultActions>> requests = new ArrayList<>();
        requests.add(() -> passQuiz(quizId));
        for (int i = 1; i < REQUESTS; i++) {
            requests.add(() -> submit(quizId, "[]"));
        }

        assertThat(sendTogether(requests)).containsOnly("200");

        assertThat(count("quiz_attempt")).isEqualTo(REQUESTS);
        assertThat(jdbcTemplate.queryForList(
                        "select finished from learning_quiz where student_id = ?", Boolean.class, studentId()))
                .containsExactly(true);
    }

    @RepeatedTest(ROUNDS)
    void everyRequestGetsTheSameCertificate() throws Exception {
        jdbcTemplate.update("update student set first_name = 'A', last_name = 'B' where id = ?", studentId());
        finishLecture(lectureId);
        passQuiz(quizId);
        Set<String> codes = new HashSet<>();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<ResultActions>> sent = new ArrayList<>();
            for (int i = 0; i < REQUESTS; i++) {
                sent.add(executor.submit(this::requestCertificate));
            }
            for (Future<ResultActions> response : sent) {
                codes.add(read(response.get(), "$.data.code"));
            }
        }

        assertThat(codes).hasSize(1);
        assertThat(count("certificate")).isEqualTo(1);
    }

    @RepeatedTest(ROUNDS)
    void anItemDeletedMeanwhileIsSavedOrNotFound() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));

        List<String> results = sendTogether(List.of(
                () -> delete(LECTURES, lectureId),
                () -> saveLecture(lectureId, 5, false),
                () -> delete(QUIZZES, quizId),
                () -> passQuiz(quizId)));

        assertThat(results.get(0)).isEqualTo("204");
        assertThat(results.get(1)).isIn("200", "lecture_not_found");
        assertThat(results.get(2)).isEqualTo("204");
        assertThat(results.get(3)).isIn("200", "quiz_not_found");
    }

    private List<String> sendTogether(Callable<ResultActions> request) throws Exception {
        return sendTogether(Collections.nCopies(REQUESTS, request));
    }

    /** Returns the status of each request, or its error code. */
    private List<String> sendTogether(List<Callable<ResultActions>> requests) throws Exception {
        List<String> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Future<ResultActions> response : executor.invokeAll(requests)) {
                String status = read(response.get(), "$.status");
                results.add(status.startsWith("2") ? status : read(response.get(), "$.data"));
            }
        }
        return results;
    }
}
