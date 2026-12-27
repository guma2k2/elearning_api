package com.backend.elearning.learning.model;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NotePostVM(
        Long id,

        @NotBlank(message = "content must not be blank")
        @Size(max = 500, message = "content must have at most 500 characters")
        String content,

        @Min(value = 0, message = "second must be at least 0")
        int second,

        Long lectureId) {}
