package com.backend.elearning.course.model;

import com.backend.elearning.course.model.AnswerVM;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record QuestionPostVM(
        Long id,
        @NotNull(message = "question must not be null")
        String title,
        Long quizId,
        List<AnswerVM> answers
) {
}
