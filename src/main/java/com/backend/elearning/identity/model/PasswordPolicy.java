package com.backend.elearning.identity.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** What admins require of new passwords. Stored in this form, and used as request and response. */
public record PasswordPolicy(
        @NotNull(message = "enabled must not be null") Boolean enabled,

        @NotNull(message = "min_length must not be null")
        @Min(value = LOWEST_MIN_LENGTH, message = "min_length must be at least " + LOWEST_MIN_LENGTH)
        Integer minLength,

        @NotNull(message = "max_length must not be null")
        @Max(value = HIGHEST_MAX_LENGTH, message = "max_length must be at most " + HIGHEST_MAX_LENGTH)
        Integer maxLength,

        @NotNull(message = "require_uppercase must not be null")
        Boolean requireUppercase,

        @NotNull(message = "require_lowercase must not be null")
        Boolean requireLowercase,

        @NotNull(message = "require_number must not be null")
        Boolean requireNumber,

        @NotNull(message = "require_special must not be null")
        Boolean requireSpecial) {

    public static final int LOWEST_MIN_LENGTH = 8;
    /** BCrypt cannot hash more than 72 bytes. */
    public static final int HIGHEST_MAX_LENGTH = 72;

    public static final PasswordPolicy DEFAULT = new PasswordPolicy(true, 8, 64, false, false, false, false);

    // Otherwise it would become a field of the response and of the stored JSON.
    @JsonIgnore
    @AssertTrue(message = "min_length must not be above max_length")
    public boolean isLengthRangeValid() {
        return minLength == null || maxLength == null || minLength <= maxLength;
    }
}
