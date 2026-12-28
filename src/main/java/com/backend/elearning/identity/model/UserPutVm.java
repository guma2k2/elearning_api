package com.backend.elearning.identity.model;

import com.backend.elearning.common.validation.EnumPattern;
import com.backend.elearning.common.validation.KnownTimeZone;
import com.backend.elearning.common.validation.SupportedLanguage;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record UserPutVm(
        Long id,
        @Email(message = "{validation.format}") String email,

        @NotBlank(message = "{validation.first_name.not_blank}")
        String firstName,

        @NotBlank(message = "{validation.last_name.not_blank}")
        String lastName,

        String password,

        @EnumPattern(name = "gender", regexp = "MALE|FEMALE")
        EGender gender,

        boolean active,
        String photo,
        int day,
        int month,
        int year,

        @EnumPattern(name = "role", regexp = "ROLE_ADMIN|ROLE_INSTRUCTOR|ROLE_STUDENT")
        ERole role,

        @KnownTimeZone String timezone,
        @SupportedLanguage String language) {}
