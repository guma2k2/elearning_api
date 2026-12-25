package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;

public record EmailChangeConfirmVM(
        @NotBlank(message = "current email code must not be blank")
        String currentEmailCode,

        @NotBlank(message = "new email code must not be blank")
        String newEmailCode) {}
