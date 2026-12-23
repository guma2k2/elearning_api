package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;

public record OutboundAuthenticationVM(
        @NotBlank String code,
        @NotBlank String state,
        @NotBlank String registrationId
) {
}
