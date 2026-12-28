package com.backend.elearning.identity.model;

import com.backend.elearning.common.validation.EnumPattern;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UserPostVm(
        @NotBlank(message = "{validation.email.not_blank}")
        @Email(message = "{validation.format}")
        @Size(max = 50, message = "{validation.email.max_length}")
        String email,

        @NotBlank(message = "{validation.first_name.not_blank}")
        @Size(max = 20, message = "{validation.first_name.max_length}")
        String firstName,

        @NotBlank(message = "{validation.last_name.not_blank}")
        @Size(max = 20, message = "{validation.last_name.max_length}")
        String lastName,

        @NotBlank(message = "{validation.password.not_blank}")
        String password,

        @NotNull(message = "{validation.gender.not_null}") @EnumPattern(name = "gender", regexp = "MALE|FEMALE")
        EGender gender,

        boolean active,

        @Size(max = 255, message = "{validation.photo.max_length}")
        String photo,

        int day,
        int month,
        int year,

        @NotNull(message = "{validation.role.not_null}")
        @EnumPattern(name = "role", regexp = "ROLE_ADMIN|ROLE_INSTRUCTOR")
        ERole role) {

    @AssertTrue(message = "{validation.birth_date.range}")
    public boolean isBirthDateValid() {
        return User.isBirthDateValid(year, month, day);
    }
}
