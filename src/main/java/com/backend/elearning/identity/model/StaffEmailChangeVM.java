package com.backend.elearning.identity.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StaffEmailChangeVM(
        @NotBlank(message = "current password must not be blank")
        String currentPassword,

        @NotBlank(message = "new email must not be blank")
        @Email(message = "email invalid format")
        @Size(max = 50, message = "email must have at most 50 characters")
        String newEmail) {}
