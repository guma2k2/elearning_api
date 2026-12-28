package com.backend.elearning.identity.model;

import com.backend.elearning.identity.internal.mfa.TotpCodes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record MfaVerifyVM(
        @NotBlank(message = "{validation.challenge_id.not_blank}")
        String challengeId,

        @NotNull(message = "{validation.code.not_null}")
        @Pattern(regexp = TotpCodes.CODE_PATTERN, message = "{validation.code.six_digits}")
        String code) {}
