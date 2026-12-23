package com.backend.elearning.identity.model;

/** A plain verification code or password on its way to an email. Never log, store or return it from the API. */
public record StudentSecret(String email, String value) {

    @Override
    public String toString() {
        return "StudentSecret[hidden]";
    }
}
