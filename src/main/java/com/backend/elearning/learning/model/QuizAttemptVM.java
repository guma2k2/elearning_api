package com.backend.elearning.learning.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

public record QuizAttemptVM(
        int score,
        boolean passed,
        boolean finished,
        int correctCount,
        int questionCount,
        List<QuestionResultVM> questions) {

    /** {@code answers} is left out until the student has finished the quiz. */
    public record QuestionResultVM(
            Long questionId,
            boolean correct,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<AnswerResultVM> answers) {}

    public record AnswerResultVM(Long id, boolean correct, String reason) {}
}
