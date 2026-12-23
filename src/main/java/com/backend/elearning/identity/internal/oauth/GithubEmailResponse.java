package com.backend.elearning.identity.internal.oauth;

public record GithubEmailResponse(
        String email,
        boolean primary,
        boolean verified
) {
}
