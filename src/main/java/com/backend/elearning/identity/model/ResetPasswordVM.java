package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The UI sends the reset token returned by /auth/verify in the "email" field. */
public record ResetPasswordVM(
        @NotBlank String email,

        @NotBlank @Size(min = 6, message = "password need at least 6 character")
        String password) {}
