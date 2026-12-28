package com.backend.elearning.identity.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** When repeated failures lock the login of an email. Stored in this form, and used as request and response. */
public record AccountLockout(
        @NotNull(message = "{validation.enabled.not_null}") Boolean enabled,

        @NotNull(message = "{validation.threshold.not_null}")
        @Min(value = 5, message = "{validation.threshold.min}")
        @Max(value = 20, message = "{validation.threshold.max}")
        Integer threshold,

        @NotNull(message = "{validation.lockout_minutes.not_null}")
        @Min(value = 1, message = "{validation.lockout_minutes.min}")
        @Max(value = 1440, message = "{validation.lockout_minutes.max}")
        Integer lockoutMinutes,

        @NotNull(message = "{validation.reset_after_minutes.not_null}")
        @Min(value = 1, message = "{validation.reset_after_minutes.min}")
        Integer resetAfterMinutes) {

    public static final AccountLockout DEFAULT = new AccountLockout(true, 10, 15, 15);

    // Otherwise it would become a field of the response and of the stored JSON.
    @JsonIgnore
    @AssertTrue(message = "{validation.reset_after_minutes.above_lockout}")
    public boolean isResetTimeValid() {
        return resetAfterMinutes == null || lockoutMinutes == null || resetAfterMinutes <= lockoutMinutes;
    }
}
