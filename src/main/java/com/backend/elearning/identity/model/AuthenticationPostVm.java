package com.backend.elearning.identity.model;

import jakarta.validation.constraints.Email;

public record AuthenticationPostVm(
        @Email(message = "{validation.email.format}") String email, String password) {}
