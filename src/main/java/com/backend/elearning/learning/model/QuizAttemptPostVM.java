package com.backend.elearning.learning.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Objects;

/** A question that is left out, or has no answer ids, counts as wrong. */
public record QuizAttemptPostVM(
        @NotNull(message = "answers must not be null")
        List<@NotNull(message = "answer must not be null") @Valid ChosenAnswersVM> answers) {

    public record ChosenAnswersVM(
            @NotNull(message = "question_id must not be null")
            Long questionId,

            List<@NotNull(message = "answer id must not be null") Long> answerIds) {}

    @AssertTrue(message = "each question must be sent only once")
    public boolean isEachQuestionSentOnce() {
        return answers == null
                || answers.stream()
                                .filter(Objects::nonNull)
                                .map(ChosenAnswersVM::questionId)
                                .distinct()
                                .count()
                        == answers.stream().filter(Objects::nonNull).count();
    }
}
