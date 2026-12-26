package com.backend.elearning.identity.model;

import jakarta.validation.constraints.Email;

public record AuthenticationPostVm(
        @Email(message = "email invalid format") String email, String password) {}
