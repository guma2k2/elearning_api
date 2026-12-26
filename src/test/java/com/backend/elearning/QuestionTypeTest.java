package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Answer;
import com.backend.elearning.course.model.Question;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.learning.model.LearningQuiz;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks the question type, and that the number of correct answers fits it. */
class QuestionTypeTest extends CourseApiTest {

    private static final String QUESTIONS = "/api/v1/admin/questions";
    private static final String QUESTION = QUESTIONS + "/{id}";
    private static final String ANSWER = QUESTIONS + "/{questionId}/answers/{answerId}";

    private Long correctAnswer;
    private Long wrongAnswer;

    /** The stored question is a single choice question with one correct and one wrong answer. */
    @BeforeEach
    void addWrongAnswer() {
        transaction.executeWithoutResult(_ -> {
            correctAnswer = answers().getFirst().getId();
            Answer wrong = Answer.builder()
                    .answerText("Wrong")
                    .question(entityManager.getReference(Question.class, questionId))
                    .build();
            entityManager.persist(wrong);
            wrongAnswer = wrong.getId();
        });
    }

    @ParameterizedTest
    @CsvSource({
        "SINGLE_CHOICE, 1, true",
        "MULTIPLE_CHOICE, 2, true",
        "MULTIPLE_CHOICE, 3, true",
        "SINGLE_CHOICE, 0, false",
        "SINGLE_CHOICE, 2, false",
        "MULTIPLE_CHOICE, 0, false",
        "MULTIPLE_CHOICE, 1, false"
    })
    void numberOfCorrectAnswersMustFitTheType(String type, int correct, boolean valid) throws Exception {
        String[] sent = new String[4];
        for (int i = 0; i < sent.length; i++) {
            sent[i] = answer(null, i < correct);
        }
        long before = questionsInQuiz();

        ResultActions result = create(type, sent);

        if (valid) {
            result.andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.type").value(type))
                    .andExpect(jsonPath("$.data.answers.length()").value(4));
            assertThat(questionsInQuiz()).isEqualTo(before + 1);
        } else {
            expectInvalidAnswers(result, type);
            assertThat(questionsInQuiz()).isEqualTo(before);
        }
    }

    private void expectInvalidAnswers(ResultActions result, String type) throws Exception {
        expectError(result, "400", ErrorCode.INVALID_CORRECT_ANSWERS);
        result.andExpect(jsonPath("$.message")
                .value(
                        type.equals("SINGLE_CHOICE")
                                ? "A single choice question must have exactly 1 correct answer"
                                : "A multiple choice question must have at least 2 correct answers"));
    }

    @Test
    void createWithoutAnswersIsRefused() throws Exception {
        expectInvalidAnswers(create("SINGLE_CHOICE"), "SINGLE_CHOICE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"title", "type", "quiz_id", "answers"})
    void everyFieldIsRequired(String field) throws Exception {
        String complete = body("Title", "SINGLE_CHOICE", answer(null, true));
        for (String body : List.of(
                complete.replace("\"%s\":".formatted(field), "\"missing\":"),
                complete.replaceFirst(
                        "\"%s\": (\"[^\"]*\"|\\d+|\\[.*])".formatted(field), "\"%s\": null".formatted(field)))) {
            assertThat(body).isNotEqualTo(complete);
            expectError(send(post(QUESTIONS), body), "400", ErrorCode.BAD_REQUEST);
            expectError(send(put(QUESTION, questionId), body), "400", ErrorCode.BAD_REQUEST);
        }
    }

    @Test
    void unknownTypeIsRefused() throws Exception {
        expectError(create("RADIO", answer(null, true)), "400", "invalid_enum_value");
        expectError(update("RADIO", answer(null, true)), "400", "invalid_enum_value");
    }

    @Test
    void storedAnswersCountAlsoWhenTheRequestLeavesThemOut() throws Exception {
        expectInvalidAnswers(update("SINGLE_CHOICE", answer(wrongAnswer, true)), "SINGLE_CHOICE");
        expectInvalidAnswers(update("SINGLE_CHOICE", answer(null, true)), "SINGLE_CHOICE");
        expectInvalidAnswers(update("SINGLE_CHOICE", answer(correctAnswer, false)), "SINGLE_CHOICE");
        assertThat(correctAnswers()).containsExactly(correctAnswer);
        assertThat(answers()).hasSize(2);
        assertThat(question().getTitle()).isEqualTo("secret-question");

        expectOk(update("SINGLE_CHOICE", answer(correctAnswer, false), answer(wrongAnswer, true)));

        assertThat(correctAnswers()).containsExactly(wrongAnswer);
    }

    @Test
    void newCorrectAnswerIsSavedAsCorrectAndTheTypeCanChange() throws Exception {
        expectOk(update("MULTIPLE_CHOICE", answer(null, true)))
                .andExpect(jsonPath("$.data.type").value("MULTIPLE_CHOICE"))
                .andExpect(jsonPath("$.data.answers[0].correct").value(true));
        assertThat(correctAnswers()).hasSize(2);

        expectInvalidAnswers(update("SINGLE_CHOICE"), "SINGLE_CHOICE");
        assertThat(question().getType()).hasToString("MULTIPLE_CHOICE");
        expectOk(update("SINGLE_CHOICE", answer(correctAnswer, false)));
        assertThat(question().getType()).hasToString("SINGLE_CHOICE");
        assertThat(correctAnswers()).hasSize(1);
    }

    @Test
    void titleChangesWithoutSendingAnswers() throws Exception {
        expectOk(update("SINGLE_CHOICE"));

        assertThat(question().getTitle()).isEqualTo("Title");
        assertThat(correctAnswers()).containsExactly(correctAnswer);
    }

    @Test
    void oldQuestionWithoutACorrectAnswerCanBeReadButNotSavedUnchanged() throws Exception {
        transaction.executeWithoutResult(
                _ -> entityManager.find(Answer.class, correctAnswer).setCorrect(false));

        mockMvc.perform(get(QUESTION, questionId).with(as(owner, "INSTRUCTOR")))
                .andExpect(jsonPath("$.status").value("200"));
        expectInvalidAnswers(update("SINGLE_CHOICE"), "SINGLE_CHOICE");
        expectOk(update("SINGLE_CHOICE", answer(wrongAnswer, true)));
    }

    @Test
    void accessIsCheckedBeforeTheAnswers() throws Exception {
        String body = body("Title", "SINGLE_CHOICE");
        RequestPostProcessor other = as(otherInstructor, "INSTRUCTOR");

        expectError(send(post(QUESTIONS), body, other), "403", ErrorCode.UNAUTHORIZED);
        expectError(send(put(QUESTION, questionId), body, other), "403", ErrorCode.UNAUTHORIZED);
    }

    @Test
    void typeIsReturnedWithTheQuestionsAndNeverInThePublicCourse() throws Exception {
        RequestPostProcessor staff = as(owner, "INSTRUCTOR");
        String questionTypes = "..questions[*].type";

        mockMvc.perform(get(QUESTION, questionId).with(staff))
                .andExpect(jsonPath("$.data.type").value("SINGLE_CHOICE"));
        mockMvc.perform(get("/api/v1/admin/courses/{id}", courseId).with(staff))
                .andExpect(jsonPath("$" + questionTypes, hasItem("SINGLE_CHOICE")));
        mockMvc.perform(get("/api/v1/admin/sections/{id}", sectionId).with(staff))
                .andExpect(jsonPath("$" + questionTypes, hasItem("SINGLE_CHOICE")));
        mockMvc.perform(get("/api/v1/courses/{slug}/learn", slug).with(as(enrolledStudent, "STUDENT")))
                .andExpect(jsonPath("$" + questionTypes, hasItem("SINGLE_CHOICE")));
        mockMvc.perform(get("/api/v1/courses/{id}", courseId).with(anonymous()))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$..questions").doesNotExist());
    }

    @Test
    void twoUpdatesAtOnceLeaveOneCorrectAnswer() throws Exception {
        Long third = transaction.execute(_ -> {
            Answer answer = Answer.builder()
                    .answerText("Third")
                    .question(entityManager.getReference(Question.class, questionId))
                    .build();
            entityManager.persist(answer);
            return answer.getId();
        });

        for (int i = 0; i < 10; i++) {
            transaction.executeWithoutResult(_ ->
                    answers().forEach(answer -> answer.setCorrect(answer.getId().equals(correctAnswer))));
            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                List<Future<ResultActions>> sent = List.of(
                        executor.submit(
                                () -> update("SINGLE_CHOICE", answer(correctAnswer, false), answer(wrongAnswer, true))),
                        executor.submit(
                                () -> update("SINGLE_CHOICE", answer(correctAnswer, false), answer(third, true))));
                for (Future<ResultActions> response : sent) {
                    String body = response.get().andReturn().getResponse().getContentAsString();
                    String status = JsonPath.read(body, "$.status");
                    if (!status.equals("200")) {
                        assertThat(JsonPath.<String>read(body, "$.data"))
                                .isEqualTo(ErrorCode.INVALID_CORRECT_ANSWERS.getCode());
                    }
                }
            }
            assertThat(correctAnswers()).hasSize(1);
        }
    }

    @Test
    void questionIsDeletedWithItsAnswersAndTheQuizProgressIsKept() throws Exception {
        LearningQuiz progress = LearningQuiz.builder()
                .student(findStudent(enrolledStudent))
                .quiz(entityManager.getReference(Quiz.class, quizId))
                .finished(true)
                .build();
        transaction.executeWithoutResult(_ -> entityManager.persist(progress));

        expectDeleted(remove(QUESTION, questionId));

        assertThat(question()).isNull();
        assertThat(answers()).isEmpty();
        assertThat(questionsInQuiz()).isZero();
        assertThat(entityManager.find(LearningQuiz.class, progress.getId()).isFinished())
                .isTrue();
        expectError(remove(QUESTION, questionId), "400", ErrorCode.QUESTION_NOT_FOUND);
    }

    @Test
    void onlyAnswersThatAreNotNeededCanBeDeleted() throws Exception {
        expectInvalidAnswers(remove(ANSWER, questionId, correctAnswer), "SINGLE_CHOICE");
        assertThat(answers()).hasSize(2);

        expectDeleted(remove(ANSWER, questionId, wrongAnswer));
        assertThat(answers()).extracting(Answer::getId).containsExactly(correctAnswer);

        expectOk(update("MULTIPLE_CHOICE", answer(null, true)));
        expectInvalidAnswers(remove(ANSWER, questionId, correctAnswer), "MULTIPLE_CHOICE");
        expectOk(update("MULTIPLE_CHOICE", answer(null, true)));
        expectDeleted(remove(ANSWER, questionId, correctAnswer));
        assertThat(correctAnswers()).hasSize(2);
    }

    @Test
    void answerIsFoundOnlyInItsOwnQuestion() throws Exception {
        Long otherAnswer = wrongAnswer;
        createCourse();
        addWrongAnswer();

        expectError(remove(ANSWER, questionId, otherAnswer), "400", ErrorCode.ANSWER_NOT_FOUND);
        expectError(remove(ANSWER, questionId, UNKNOWN_ID), "400", ErrorCode.ANSWER_NOT_FOUND);
        expectError(remove(ANSWER, UNKNOWN_ID, wrongAnswer), "400", ErrorCode.QUESTION_NOT_FOUND);

        assertThat(entityManager.find(Answer.class, otherAnswer)).isNotNull();
        assertThat(answers()).hasSize(2);
    }

    @Test
    void onlyOneOfTwoCorrectAnswersCanBeDeletedAtTheSameTime() throws Exception {
        expectOk(update("MULTIPLE_CHOICE", answer(null, true), answer(null, true)));

        for (int i = 0; i < 10; i++) {
            List<Long> correct = correctAnswers();
            assertThat(correct).hasSize(3);
            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                List<Future<ResultActions>> sent = List.of(
                        executor.submit(() -> remove(ANSWER, questionId, correct.get(0))),
                        executor.submit(() -> remove(ANSWER, questionId, correct.get(1))));
                List<String> codes = new ArrayList<>();
                for (Future<ResultActions> response : sent) {
                    String body = response.get().andReturn().getResponse().getContentAsString();
                    codes.add(JsonPath.<String>read(body, "$.data"));
                }
                assertThat(codes).containsExactlyInAnyOrder(null, ErrorCode.INVALID_CORRECT_ANSWERS.getCode());
            }
            assertThat(correctAnswers()).hasSize(2);
            expectOk(update("MULTIPLE_CHOICE", answer(null, true)));
        }
    }

    private ResultActions remove(String path, Object... ids) throws Exception {
        return mockMvc.perform(delete(path, ids).with(as(owner, "INSTRUCTOR")));
    }

    private static void expectDeleted(ResultActions result) throws Exception {
        result.andExpect(jsonPath("$.status").value("204"));
    }

    private ResultActions create(String type, String... answers) throws Exception {
        return send(post(QUESTIONS), body("Title", type, answers));
    }

    private ResultActions update(String type, String... answers) throws Exception {
        return send(put(QUESTION, questionId), body("Title", type, answers));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request, body, as(owner, "INSTRUCTOR"));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body, RequestPostProcessor caller)
            throws Exception {
        return mockMvc.perform(
                request.contentType(MediaType.APPLICATION_JSON).content(body).with(caller));
    }

    private static ResultActions expectOk(ResultActions result) throws Exception {
        return result.andExpect(jsonPath("$.status").value("200"));
    }

    private String body(String title, String type, String... answers) {
        return "{\"title\": \"%s\", \"type\": \"%s\", \"quiz_id\": %d, \"answers\": [%s]}"
                .formatted(title, type, quizId, String.join(", ", Arrays.asList(answers)));
    }

    private static String answer(Long id, boolean correct) {
        return "{\"id\": %d, \"answer_text\": \"Text\", \"reason\": \"\", \"correct\": %b}".formatted(id, correct);
    }

    private Question question() {
        return entityManager.find(Question.class, questionId);
    }

    private List<Answer> answers() {
        return entityManager
                .createQuery("select a from Answer a where a.question.id = :id order by a.id", Answer.class)
                .setParameter("id", questionId)
                .getResultList();
    }

    private List<Long> correctAnswers() {
        return answers().stream().filter(Answer::isCorrect).map(Answer::getId).toList();
    }

    private long questionsInQuiz() {
        return entityManager
                .createQuery("select count(q) from Question q where q.quiz.id = :id", Long.class)
                .setParameter("id", quizId)
                .getSingleResult();
    }
}
