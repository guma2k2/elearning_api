package com.backend.elearning.identity.model;

import org.jspecify.annotations.Nullable;

/**
 * The token is null after registration, because the email is not verified yet. Both the token and the user are null when
 * the login still needs a code. Then the challenge id is set.
 */
public record AuthenticationVm(
        @Nullable String token,
        @Nullable UserVm user,
        boolean mfaRequired,
        @Nullable String challengeId) {

    public AuthenticationVm(@Nullable String token, UserVm user) {
        this(token, user, false, null);
    }

    public static AuthenticationVm withChallenge(String challengeId) {
        return new AuthenticationVm(null, null, true, challengeId);
    }
}
