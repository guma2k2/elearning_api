package com.backend.elearning.learning.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CertificateRevokeVM(
        @NotBlank(message = "reason must not be blank")
        @Size(max = 255, message = "reason must have at most 255 characters")
        String reason) {}
