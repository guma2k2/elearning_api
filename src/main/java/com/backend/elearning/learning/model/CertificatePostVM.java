package com.backend.elearning.learning.model;

import jakarta.validation.constraints.NotNull;

public record CertificatePostVM(
        @NotNull(message = "{validation.course_id.not_null}")
        Long courseId) {}
