package com.backend.elearning.course.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnswerVM(
        Long id,

        @NotBlank(message = "{validation.answer_text.not_blank}")
        @Size(max = 2_000, message = "{validation.answer_text.max_length}")
        String answerText,

        @Size(max = 2_000, message = "{validation.reason.max_length}")
        String reason,

        boolean correct) {
    public static AnswerVM fromModel(Answer answer) {
        return new AnswerVM(answer.getId(), answer.getAnswerText(), answer.getReason(), answer.isCorrect());
    }
}
