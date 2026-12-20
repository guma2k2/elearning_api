package com.backend.elearning.identity.model;

public record OutboundUserRequest(String email, String givenName, String familyName, String picture) {
}
