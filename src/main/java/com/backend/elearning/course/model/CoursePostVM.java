package com.backend.elearning.course.model;

import com.backend.elearning.common.validation.EnumPattern;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CoursePostVM(
        Long id,

        @NotBlank(message = "title must not be blank")
        @Size(max = 60, message = "title must have at most 60 characters")
        String title,

        String headline,

        String[] objectives,

        String[] requirements,

        String[] targetAudiences,

        String description,

        @EnumPattern(name = "level", regexp = "Beginner|Intermediate|Expert|AllLevel")
        ELevel level,

        Long price,
        String image,
        boolean free,

        @NotNull(message = "category_id must not be null") Integer categoryId) {

    @AssertTrue(message = "price must be at least 1 for a paid course")
    public boolean isPriceValid() {
        return Course.isPriceValid(free, price);
    }
}
