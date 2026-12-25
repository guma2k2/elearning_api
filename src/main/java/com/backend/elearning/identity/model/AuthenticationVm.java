package com.backend.elearning.identity.model;

import org.jspecify.annotations.Nullable;

/** The token is null after registration, because the email is not verified yet. */
public record AuthenticationVm(@Nullable String token, UserVm user) {}
