package com.backend.elearning.identity.internal;

/** What a login was checked against, read again to see whether it has changed since. */
public record AccountCredentials(String email, String password, boolean active) {}
