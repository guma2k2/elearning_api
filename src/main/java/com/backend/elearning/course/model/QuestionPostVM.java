package com.backend.elearning.course.model;

import jakarta.validation.constraints.NotNull;
import java.util.List;

public record QuestionPostVM(
        Long id,
        @NotNull(message = "title must not be null") String title,
        @NotNull(message = "type must not be null") QuestionType type,
        @NotNull(message = "quiz_id must not be null") Long quizId,
        @NotNull(message = "answers must not be null") List<AnswerVM> answers) {}
