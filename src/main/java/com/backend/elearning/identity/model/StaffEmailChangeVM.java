package com.backend.elearning.identity.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StaffEmailChangeVM(
        @NotBlank(message = "{validation.password_change.current_password.not_blank}")
        String currentPassword,

        @NotBlank(message = "{validation.new_email.not_blank}")
        @Email(message = "{validation.email.format}")
        @Size(max = 50, message = "{validation.email.max_length}")
        String newEmail) {}
