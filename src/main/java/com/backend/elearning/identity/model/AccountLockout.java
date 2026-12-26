package com.backend.elearning.identity.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** When repeated failures lock the login of an email. Stored in this form, and used as request and response. */
public record AccountLockout(
        @NotNull(message = "enabled must not be null") Boolean enabled,

        @NotNull(message = "threshold must not be null")
        @Min(value = 5, message = "threshold must be at least 5")
        @Max(value = 20, message = "threshold must be at most 20")
        Integer threshold,

        @NotNull(message = "lockout_minutes must not be null")
        @Min(value = 1, message = "lockout_minutes must be at least 1")
        @Max(value = 1440, message = "lockout_minutes must be at most 1440")
        Integer lockoutMinutes,

        @NotNull(message = "reset_after_minutes must not be null")
        @Min(value = 1, message = "reset_after_minutes must be at least 1")
        Integer resetAfterMinutes) {

    public static final AccountLockout DEFAULT = new AccountLockout(true, 10, 15, 15);

    // Otherwise it would become a field of the response and of the stored JSON.
    @JsonIgnore
    @AssertTrue(message = "reset_after_minutes must not be above lockout_minutes")
    public boolean isResetTimeValid() {
        return resetAfterMinutes == null || lockoutMinutes == null || resetAfterMinutes <= lockoutMinutes;
    }
}
