package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.QuestionType;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Grading quizzes and hiding the answers (spec 014, part B). */
class LearningQuizTest extends LearningApiTest {

    private static final String QUIZ = "$.data.course.sections[0].curriculums[1]";

    @ParameterizedTest
    @CsvSource({"5, 4, 80, true", "5, 3, 60, false", "24, 19, 79, false", "3, 3, 100, true", "3, 0, 0, false"})
    void eightyPercentPasses(int questions, int correct, int score, boolean passed) throws Exception {
        Long quiz = addQuiz(3);
        // Never counts, because no answer is correct.
        addQuestion(quiz, QuestionType.SINGLE_CHOICE, false);
        List<Long> ids = IntStream.range(0, questions)
                .mapToObj(_ -> addQuestion(quiz, QuestionType.SINGLE_CHOICE, true, false))
                .toList();

        submit(quiz, answerFirst(ids, correct))
                .andExpect(jsonPath("$.data.score").value(score))
                .andExpect(jsonPath("$.data.passed").value(passed))
                .andExpect(jsonPath("$.data.finished").value(passed))
                .andExpect(jsonPath("$.data.correct_count").value(correct))
                .andExpect(jsonPath("$.data.question_count").value(questions))
                .andExpect(jsonPath("$.data.questions.length()").value(questions));
        assertThat(jdbcTemplate.queryForMap(
                        "select correct_count, question_count, passed, submitted_at::text from quiz_attempt where quiz_id = ?",
                        quiz))
                .containsEntry("correct_count", correct)
                .containsEntry("question_count", questions)
                .containsEntry("passed", passed)
                .containsEntry("submitted_at", "2027-01-10 12:00:00+00");
    }

    /** Leaves out the other questions. */
    private String answerFirst(List<Long> questions, int count) {
        return questions.stream()
                .limit(count)
                .map(question -> chosen(question, answers(question, true)))
                .collect(Collectors.joining(",", "[", "]"));
    }

    @Test
    void aMultipleChoiceQuestionNeedsExactlyTheCorrectAnswers() throws Exception {
        Long quiz = addQuiz(3);
        Long question = addQuestion(quiz, QuestionType.MULTIPLE_CHOICE, true, true, false);
        List<Long> correct = answers(question, true);
        Long wrong = answers(question, false).getFirst();

        expectScore(quiz, chosen(question, List.of(correct.getFirst())), 0);
        expectScore(quiz, chosen(question, List.of(correct.get(0), correct.get(1), wrong)), 0);
        expectScore(quiz, chosen(question, List.of()), 0);
        expectScore(quiz, "{\"question_id\": %d}".formatted(question), 0);
        expectScore(quiz, "", 0);
        expectScore(quiz, chosen(question, correct.reversed()), 100);
    }

    @Test
    void aSingleChoiceQuestionNeedsExactlyOneAnswer() throws Exception {
        Long quiz = addQuiz(3);
        Long question = addQuestion(quiz, QuestionType.SINGLE_CHOICE, true, false);
        Long correct = answers(question, true).getFirst();
        Long wrong = answers(question, false).getFirst();

        expectScore(quiz, chosen(question, List.of(wrong)), 0);
        expectScore(quiz, chosen(question, List.of(correct, wrong)), 0);
        expectScore(quiz, chosen(question, List.of(correct)), 100);
    }

    private void expectScore(Long quiz, String answer, int score) throws Exception {
        submit(quiz, "[" + answer + "]").andExpect(jsonPath("$.data.score").value(score));
    }

    @Test
    void theCorrectAnswersAreHiddenUntilTheQuizIsFinished() throws Exception {
        expectHiddenOnTheLearningScreen(true);
        submit(quizId, "[]")
                .andExpect(jsonPath("$.data.questions[0].question_id").value(questionId))
                .andExpect(jsonPath("$.data.questions[0].correct").value(false))
                .andExpect(jsonPath("$.data.questions[0].answers").doesNotExist())
                .andExpect(content().string(not(containsString("secret-reason"))));
        expectHiddenOnTheLearningScreen(true);

        passQuiz(quizId)
                .andExpect(jsonPath("$.data.questions[0].answers[0].id")
                        .value(answers(questionId, true).getFirst()))
                .andExpect(jsonPath("$.data.questions[0].answers[0].correct").value(true))
                .andExpect(jsonPath("$.data.questions[0].answers[0].reason").value("secret-reason"));
        expectHiddenOnTheLearningScreen(false);
        // The quiz stays finished, so a later failed attempt still shows them.
        submit(quizId, "[]")
                .andExpect(jsonPath("$.data.questions[0].answers[0].correct").value(true));
    }

    private void expectHiddenOnTheLearningScreen(boolean hidden) throws Exception {
        String answer = QUIZ + ".questions[0].answers[0]";
        learn().andExpect(jsonPath(answer + ".answer_text").value("secret-answer"))
                .andExpect(
                        hidden
                                ? jsonPath(answer + ".correct").doesNotExist()
                                : jsonPath(answer + ".correct").value(true))
                .andExpect(
                        hidden
                                ? jsonPath(answer + ".reason").doesNotExist()
                                : jsonPath(answer + ".reason").value("secret-reason"));
        for (RequestPostProcessor staff : List.of(instructor(), ADMIN)) {
            mockMvc.perform(get("/api/v1/courses/{slug}/learn", slug).with(staff))
                    .andExpect(jsonPath(answer + ".correct").value(true))
                    .andExpect(jsonPath(answer + ".reason").value("secret-reason"))
                    .andExpect(jsonPath(QUIZ + ".finished").value(false));
        }
    }

    @Test
    void theBestScoreIsTheHighestOne() throws Exception {
        addQuestion(quizId, QuestionType.SINGLE_CHOICE, true);
        addQuestion(quizId, QuestionType.SINGLE_CHOICE, true);
        learn().andExpect(jsonPath(QUIZ + ".best_score").value(nullValue()));

        submit(quizId, "[" + chosen(questionId, answers(questionId, true)) + "]");
        submit(quizId, "[]");

        learn().andExpect(jsonPath(QUIZ + ".best_score").value(33))
                .andExpect(jsonPath(QUIZ + ".finished").value(false));
        assertThat(count("quiz_attempt")).isEqualTo(2);
        assertThat(count("learning_quiz")).isEqualTo(1);
    }

    @Test
    void wrongAttemptsAreNotStored() throws Exception {
        Long otherQuiz = addQuiz(3);
        Long otherQuestion = addQuestion(otherQuiz, QuestionType.SINGLE_CHOICE, true);
        Long notGradable = addQuiz(4);
        String own = chosen(questionId, answers(questionId, true));

        expectError(submit(quizId, "[" + chosen(otherQuestion, List.of()) + "]"), "400", ErrorCode.QUESTION_NOT_FOUND);
        expectError(
                submit(quizId, "[" + chosen(questionId, answers(otherQuestion, true)) + "]"),
                "400",
                ErrorCode.ANSWER_NOT_FOUND);
        expectError(submit(quizId, "[" + own + "," + own + "]"), "400", ErrorCode.BAD_REQUEST);
        expectError(submit(quizId, "null"), "400", ErrorCode.BAD_REQUEST);
        expectError(submit(quizId, "[null]"), "400", ErrorCode.BAD_REQUEST);
        expectError(submit(quizId, "[{\"answer_ids\": []}]"), "400", ErrorCode.BAD_REQUEST);
        expectError(submit(notGradable, "[]"), "400", ErrorCode.QUIZ_NOT_GRADABLE);
        expectError(submit(UNKNOWN_ID, "[]"), "400", ErrorCode.QUIZ_NOT_FOUND);

        assertThat(count("quiz_attempt")).isZero();
        assertThat(count("learning_quiz")).isZero();
    }

    @Test
    void theClientCanNoLongerFinishAQuizItself() throws Exception {
        send(HttpMethod.POST, "/api/v1/learning-quizzes", """
                {"quiz_id": %d, "finished": true}""".formatted(quizId), student());

        assertThat(count("learning_quiz")).isZero();
    }
}
