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

        @NotBlank(message = "{validation.title.not_blank}") @Size(max = 60, message = "{validation.title.max_length}")
        String title,

        @Size(max = 255, message = "{validation.headline.max_length}")
        String headline,

        String[] objectives,

        String[] requirements,

        String[] targetAudiences,

        String description,

        @EnumPattern(name = "level", regexp = "Beginner|Intermediate|Expert|AllLevel")
        ELevel level,

        Long price,

        @Size(max = 255, message = "{validation.image.max_length}")
        String image,

        boolean free,

        @NotNull(message = "{validation.category_id.not_null}")
        Integer categoryId) {

    private static final int MAX_LINE_LENGTH = 255;

    @AssertTrue(message = "{validation.price.paid_course}")
    public boolean isPriceValid() {
        return Course.isPriceValid(free, price);
    }

    @AssertTrue(message = "{validation.course_lines.max_length}")
    public boolean isLineLengthValid() {
        return Stream.of(objectives, requirements, targetAudiences)
                .filter(Objects::nonNull)
                .flatMap(Arrays::stream)
                .filter(Objects::nonNull)
                .allMatch(line -> line.length() <= MAX_LINE_LENGTH);
    }
}
