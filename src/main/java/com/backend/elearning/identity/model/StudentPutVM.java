package com.backend.elearning.identity.model;

import jakarta.validation.constraints.NotBlank;

/** Email and password are here only so that a request that still sends them can be rejected. */
public record StudentPutVM(
        Long id,
        String email,
        @NotBlank(message = "first name must not be blank") String firstName,
        @NotBlank(message = "last name must not be blank") String lastName,
        String password,
        String gender,
        String photo,
        Integer day,
        Integer month,
        Integer year) {}
