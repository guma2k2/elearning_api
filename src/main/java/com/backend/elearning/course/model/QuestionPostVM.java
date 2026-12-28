package com.backend.elearning.course.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record QuestionPostVM(
        Long id,

        @NotBlank(message = "{validation.title.not_blank}")
        @Size(max = 2_000, message = "{validation.title.max_length}")
        String title,

        @NotNull(message = "{validation.type.not_null}") QuestionType type,
        @NotNull(message = "{validation.quiz_id.not_null}") Long quizId,

        @NotNull(message = "{validation.answers.not_null}")
        List<@NotNull(message = "{validation.answer.not_null}") @Valid AnswerVM> answers) {}
