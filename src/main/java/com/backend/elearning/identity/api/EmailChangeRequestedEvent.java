package com.backend.elearning.identity.api;

/** Carries no codes, because published events are stored in the database. */
public record EmailChangeRequestedEvent(Long studentId) {}
