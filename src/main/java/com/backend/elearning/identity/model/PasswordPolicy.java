package com.backend.elearning.identity.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** What admins require of new passwords. Stored in this form, and used as request and response. */
public record PasswordPolicy(
        @NotNull(message = "{validation.enabled.not_null}") Boolean enabled,

        @NotNull(message = "{validation.min_length.not_null}")
        @Min(value = LOWEST_MIN_LENGTH, message = "{validation.min_length.min}")
        Integer minLength,

        @NotNull(message = "{validation.max_length.not_null}")
        @Max(value = HIGHEST_MAX_LENGTH, message = "{validation.max_length.max}")
        Integer maxLength,

        @NotNull(message = "{validation.require_uppercase.not_null}")
        Boolean requireUppercase,

        @NotNull(message = "{validation.require_lowercase.not_null}")
        Boolean requireLowercase,

        @NotNull(message = "{validation.require_number.not_null}")
        Boolean requireNumber,

        @NotNull(message = "{validation.require_special.not_null}")
        Boolean requireSpecial) {

    public static final int LOWEST_MIN_LENGTH = 8;
    /** BCrypt cannot hash more than 72 bytes. */
    public static final int HIGHEST_MAX_LENGTH = 72;

    public static final PasswordPolicy DEFAULT = new PasswordPolicy(true, 8, 64, false, false, false, false);

    // Otherwise it would become a field of the response and of the stored JSON.
    @JsonIgnore
    @AssertTrue(message = "{validation.min_length.above_max}")
    public boolean isLengthRangeValid() {
        return minLength == null || maxLength == null || minLength <= maxLength;
    }
}
