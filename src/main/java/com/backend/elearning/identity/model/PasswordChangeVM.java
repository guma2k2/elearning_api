package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;

public record PasswordChangeVM(
        @NotBlank(message = "{validation.password_change.current_password.not_blank}")
        String currentPassword,

        @NotBlank(message = "{validation.new_password.not_blank}")
        String newPassword) {}
