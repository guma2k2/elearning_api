package com.backend.elearning.identity.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;

public record AuthenticationPostVm(
        @Email(message = "email invalid format") String email,

        @Min(message = "password need at least 6 character", value = 6)
        String password) {}
