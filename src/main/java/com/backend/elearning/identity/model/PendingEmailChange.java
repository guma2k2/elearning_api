package com.backend.elearning.identity.model;

public record PendingEmailChange(String currentEmailCode, String newEmailCode, String newEmail) {}
