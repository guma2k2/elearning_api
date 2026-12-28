package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;

public record TotpSetupPostVM(
        @NotBlank(message = "{validation.password_change.current_password.not_blank}")
        String currentPassword) {}
