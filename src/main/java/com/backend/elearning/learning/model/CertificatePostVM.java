package com.backend.elearning.learning.model;

import jakarta.validation.constraints.NotNull;

public record CertificatePostVM(
        @NotNull(message = "course_id must not be null") Long courseId) {}
