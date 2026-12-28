package com.backend.elearning.learning.model;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NotePostVM(
        Long id,

        @NotBlank(message = "{validation.content.not_blank}")
        @Size(max = 500, message = "{validation.content.max_length}")
        String content,

        @Min(value = 0, message = "{validation.second.min}") int second,

        Long lectureId) {}
