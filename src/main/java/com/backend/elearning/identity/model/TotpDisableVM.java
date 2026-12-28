package com.backend.elearning.identity.model;

import com.backend.elearning.identity.internal.mfa.TotpCodes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record TotpDisableVM(
        @NotBlank(message = "{validation.password_change.current_password.not_blank}")
        String currentPassword,

        @NotNull(message = "{validation.code.not_null}")
        @Pattern(regexp = TotpCodes.CODE_PATTERN, message = "{validation.code.six_digits}")
        String code) {}
