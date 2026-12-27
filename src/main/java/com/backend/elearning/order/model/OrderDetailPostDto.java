package com.backend.elearning.order.model;

import jakarta.validation.constraints.NotNull;

public record OrderDetailPostDto(
        @NotNull(message = "course_id must not be null") Long courseId) {}
