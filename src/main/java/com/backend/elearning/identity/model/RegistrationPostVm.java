package com.backend.elearning.identity.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record RegistrationPostVm(
        @NotBlank(message = "{validation.first_name.not_blank}")
        String firstName,

        @NotBlank(message = "{validation.last_name.not_blank}")
        String lastName,

        @Email(message = "{validation.email.format}") String email,

        @NotBlank(message = "{validation.password.not_blank}")
        String password) {}
