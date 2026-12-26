package com.backend.elearning.course.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SectionPostVM(
        Long id,

        @NotBlank(message = "title must not be blank")
        @Size(max = 255, message = "title must have at most 255 characters")
        String title,

        float number,

        @Size(max = 255, message = "objective must have at most 255 characters")
        String objective,

        @NotNull(message = "course_id must not be null") Long courseId) {}
