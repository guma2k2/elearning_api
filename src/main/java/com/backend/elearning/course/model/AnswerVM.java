package com.backend.elearning.course.model;

import jakarta.validation.constraints.NotNull;

public record AnswerVM(
         Long id,
         @NotNull(message = "answer test must not be null")
         String answerText,
         String reason,
         boolean correct
) {
    public static AnswerVM fromModel(Answer answer) {
        return new AnswerVM(answer.getId(), answer.getAnswerText(), answer.getReason(), answer.isCorrect());
    }
}
