package com.backend.elearning.identity.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record RegistrationPostVm(
        @NotBlank(message = "first name must not be blank") String firstName,
        @NotBlank(message = "last name must not be blank") String lastName,
        @Email(message = "email invalid format") String email,

        @NotBlank(message = "password must not be blank") String password) {}
