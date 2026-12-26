package com.backend.elearning.review.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ReviewPostVM(
        Long courseId,
        String content,

        @NotNull(message = "rating star must not be null")
        @Min(value = 1, message = "rating star must be from 1 to 5")
        @Max(value = 5, message = "rating star must be from 1 to 5")
        Integer ratingStar) {}
