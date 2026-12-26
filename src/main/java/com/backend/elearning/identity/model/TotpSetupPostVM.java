package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;

public record TotpSetupPostVM(
        @NotBlank(message = "current password must not be blank")
        String currentPassword) {}
