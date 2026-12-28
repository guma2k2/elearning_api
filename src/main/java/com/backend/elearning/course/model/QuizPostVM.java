package com.backend.elearning.course.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record QuizPostVM(
        Long id,

        @NotBlank(message = "{validation.title.not_blank}") @Size(max = 255, message = "{validation.title.max_length}")
        String title,

        float number,

        @Size(max = 2_000, message = "{validation.description.max_length}")
        String description,

        @NotNull(message = "{validation.section_id.not_null}")
        Long sectionId) {}
