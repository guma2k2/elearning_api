package com.backend.elearning.course.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnswerVM(
        Long id,

        @NotBlank(message = "answer_text must not be blank")
        @Size(max = 2_000, message = "answer_text must have at most 2000 characters")
        String answerText,

        @Size(max = 2_000, message = "reason must have at most 2000 characters")
        String reason,

        boolean correct) {
    public static AnswerVM fromModel(Answer answer) {
        return new AnswerVM(answer.getId(), answer.getAnswerText(), answer.getReason(), answer.isCorrect());
    }
}
