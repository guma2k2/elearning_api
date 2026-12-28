package com.backend.elearning.identity.model;

import com.backend.elearning.common.validation.EnumPattern;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record UserPostVm(
        @Email(message = "{validation.format}") String email,

        @NotBlank(message = "{validation.first_name.not_blank}")
        String firstName,

        @NotBlank(message = "{validation.last_name.not_blank}")
        String lastName,

        @NotBlank(message = "{validation.password.not_blank}")
        String password,

        @EnumPattern(name = "gender", regexp = "MALE|FEMALE")
        EGender gender,

        boolean active,
        String photo,
        int day,
        int month,
        int year,

        @EnumPattern(name = "role", regexp = "ROLE_ADMIN|ROLE_INSTRUCTOR|ROLE_STUDENT")
        ERole role) {}
