package com.backend.elearning.learning.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CertificateRevokeVM(
        @NotBlank(message = "{validation.reason.not_blank}")
        @Size(max = 255, message = "{validation.reason.max_length}")
        String reason) {}
