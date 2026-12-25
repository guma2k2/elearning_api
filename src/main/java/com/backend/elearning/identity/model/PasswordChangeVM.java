package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordChangeVM(
        @NotBlank(message = "current password must not be blank")
        String currentPassword,

        @NotBlank(message = "new password must not be blank")
        @Size(min = 6, message = "new password must have at least 6 characters")
        String newPassword) {}
