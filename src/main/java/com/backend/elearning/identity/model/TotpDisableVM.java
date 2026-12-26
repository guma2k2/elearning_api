package com.backend.elearning.identity.model;

import com.backend.elearning.identity.internal.mfa.TotpCodes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record TotpDisableVM(
        @NotBlank(message = "current password must not be blank")
        String currentPassword,

        @NotNull(message = "code must not be null")
        @Pattern(regexp = TotpCodes.CODE_PATTERN, message = "code must have 6 digits")
        String code) {}
