package com.backend.elearning.identity.api;

/** Carries no code, because published events are stored in the database. */
public record VerificationCodeRequestedEvent(Long studentId) {
}
