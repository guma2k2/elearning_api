package com.backend.elearning.course.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record QuizPostVM(
        Long id,

        @NotBlank(message = "title must not be blank")
        @Size(max = 255, message = "title must have at most 255 characters")
        String title,

        float number,

        @Size(max = 2_000, message = "description must have at most 2000 characters")
        String description,

        @NotNull(message = "section_id must not be null") Long sectionId) {}
