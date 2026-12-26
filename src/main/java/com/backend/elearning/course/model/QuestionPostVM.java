package com.backend.elearning.course.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record QuestionPostVM(
        Long id,

        @NotBlank(message = "title must not be blank")
        @Size(max = 2_000, message = "title must have at most 2000 characters")
        String title,

        @NotNull(message = "type must not be null") QuestionType type,
        @NotNull(message = "quiz_id must not be null") Long quizId,

        @NotNull(message = "answers must not be null")
        List<@NotNull(message = "answer must not be null") @Valid AnswerVM> answers) {}
