package com.backend.elearning.review.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The course of a review never changes, so a course_id is ignored. */
public record ReviewPutVM(
        @NotBlank(message = "content must not be blank")
        @Size(max = 2000, message = "content must have at most 2000 characters")
        String content,

        @NotNull(message = "rating star must not be null")
        @Min(value = 1, message = "rating star must be from 1 to 5")
        @Max(value = 5, message = "rating star must be from 1 to 5")
        Integer ratingStar) {}
