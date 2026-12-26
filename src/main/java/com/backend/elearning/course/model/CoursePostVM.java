package com.backend.elearning.course.model;

import com.backend.elearning.common.validation.EnumPattern;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Stream;

public record CoursePostVM(
        Long id,

        @NotBlank(message = "title must not be blank")
        @Size(max = 60, message = "title must have at most 60 characters")
        String title,

        @Size(max = 255, message = "headline must have at most 255 characters")
        String headline,

        String[] objectives,

        String[] requirements,

        String[] targetAudiences,

        String description,

        @EnumPattern(name = "level", regexp = "Beginner|Intermediate|Expert|AllLevel")
        ELevel level,

        Long price,

        @Size(max = 255, message = "image must have at most 255 characters")
        String image,

        boolean free,

        @NotNull(message = "category_id must not be null") Integer categoryId) {

    private static final int MAX_LINE_LENGTH = 255;

    @AssertTrue(message = "price must be at least 1 for a paid course")
    public boolean isPriceValid() {
        return Course.isPriceValid(free, price);
    }

    @AssertTrue(message = "each line of objectives, requirements and target_audiences must have at most 255 characters")
    public boolean isLineLengthValid() {
        return Stream.of(objectives, requirements, targetAudiences)
                .filter(Objects::nonNull)
                .flatMap(Arrays::stream)
                .filter(Objects::nonNull)
                .allMatch(line -> line.length() <= MAX_LINE_LENGTH);
    }
}
