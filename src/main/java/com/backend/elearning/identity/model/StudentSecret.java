package com.backend.elearning.identity.model;

import java.util.Locale;

/**
 * A plain verification code or password on its way to an email in the language of the student. Never log, store or return
 * it from the API.
 */
public record StudentSecret(String email, String value, Locale language) {

    @Override
    public String toString() {
        return "StudentSecret[hidden]";
    }
}
