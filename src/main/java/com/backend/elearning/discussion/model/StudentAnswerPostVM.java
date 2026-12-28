package com.backend.elearning.discussion.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StudentAnswerPostVM(
        Long id,

        @NotBlank(message = "{validation.content.not_blank}")
        @Size(max = 5000, message = "{validation.content.max_length}")
        String content,

        @NotNull(message = "{validation.question_lecture_id.not_null}")
        Long questionLectureId) {}
