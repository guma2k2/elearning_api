package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;

public record PasswordChangeVM(
        @NotBlank(message = "current password must not be blank")
        String currentPassword,

        @NotBlank(message = "new password must not be blank")
        String newPassword) {}
