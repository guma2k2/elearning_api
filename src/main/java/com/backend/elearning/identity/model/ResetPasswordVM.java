package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;

/** The UI sends the reset token returned by /auth/verify in the "email" field. */
public record ResetPasswordVM(
        @NotBlank String email,

        @NotBlank(message = "{validation.password.not_blank}")
        String password) {}
