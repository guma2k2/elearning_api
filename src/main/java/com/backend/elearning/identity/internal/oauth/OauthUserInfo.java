package com.backend.elearning.identity.internal.oauth;

public record OauthUserInfo(
        String email,
        boolean emailVerified,
        String firstName,
        String lastName,
        String photo
) {
}
