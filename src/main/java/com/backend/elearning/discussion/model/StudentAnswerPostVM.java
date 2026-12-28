package com.backend.elearning.discussion.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StudentAnswerPostVM(
        Long id,

        @NotBlank(message = "content must not be blank")
        @Size(max = 5000, message = "content must have at most 5000 characters")
        String content,

        @NotNull(message = "question lecture id must not be null")
        Long questionLectureId) {}
