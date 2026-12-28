package com.backend.elearning.identity.model;

import com.backend.elearning.common.validation.EnumPattern;
import com.backend.elearning.common.validation.KnownTimeZone;
import com.backend.elearning.common.validation.SupportedLanguage;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UserPutVm(
        Long id,

        @Email(message = "{validation.format}") @Size(min = 1, max = 50, message = "{validation.email.length}")
        String email,

        @NotBlank(message = "{validation.first_name.not_blank}")
        @Size(max = 20, message = "{validation.first_name.max_length}")
        String firstName,

        @NotBlank(message = "{validation.last_name.not_blank}")
        @Size(max = 20, message = "{validation.last_name.max_length}")
        String lastName,

        String password,

        @NotNull(message = "{validation.gender.not_null}") @EnumPattern(name = "gender", regexp = "MALE|FEMALE")
        EGender gender,

        boolean active,

        @Size(max = 255, message = "{validation.photo.max_length}")
        String photo,

        int day,
        int month,
        int year,

        @KnownTimeZone String timezone,
        @SupportedLanguage String language) {

    @AssertTrue(message = "{validation.birth_date.range}")
    public boolean isBirthDateValid() {
        return User.isBirthDateValid(year, month, day);
    }
}
