package com.backend.elearning.order.model;

import jakarta.validation.constraints.NotNull;

public record OrderDetailPostDto(
        @NotNull(message = "{validation.course_id.not_null}")
        Long courseId) {}
