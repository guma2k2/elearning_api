package com.backend.elearning.learning.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Objects;

/** A question that is left out, or has no answer ids, counts as wrong. */
public record QuizAttemptPostVM(
        @NotNull(message = "{validation.answers.not_null}")
        List<@NotNull(message = "{validation.answer.not_null}") @Valid ChosenAnswersVM> answers) {

    public record ChosenAnswersVM(
            @NotNull(message = "{validation.question_id.not_null}")
            Long questionId,

            List<@NotNull(message = "{validation.answer_id.not_null}") Long> answerIds) {}

    @AssertTrue(message = "{validation.questions.unique}")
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
