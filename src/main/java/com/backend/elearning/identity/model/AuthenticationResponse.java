package com.backend.elearning.identity.model;

public record AuthenticationResponse (
        String token,
        boolean authenticated
) {
}
