package com.backend.elearning.review.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewPostVM(
        @NotNull(message = "{validation.review.course_id.not_null}")
        Long courseId,

        @NotBlank(message = "{validation.content.not_blank}")
        @Size(max = 2000, message = "{validation.content.max_length}")
        String content,

        @NotNull(message = "{validation.rating_star.not_null}")
        @Min(value = 1, message = "{validation.rating_star.range}")
        @Max(value = 5, message = "{validation.rating_star.range}")
        Integer ratingStar) {}
