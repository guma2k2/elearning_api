package com.backend.elearning.course.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SectionPostVM(
        Long id,

        @NotBlank(message = "{validation.title.not_blank}") @Size(max = 255, message = "{validation.title.max_length}")
        String title,

        float number,

        @Size(max = 255, message = "{validation.objective.max_length}")
        String objective,

        @NotNull(message = "{validation.course_id.not_null}")
        Long courseId) {}
