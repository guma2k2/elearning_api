package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;

public record EmailChangeConfirmVM(
        @NotBlank(message = "{validation.current_email_code.not_blank}")
        String currentEmailCode,

        @NotBlank(message = "{validation.new_email_code.not_blank}")
        String newEmailCode) {}
