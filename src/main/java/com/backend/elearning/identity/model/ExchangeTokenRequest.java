package com.backend.elearning.identity.model;

public record ExchangeTokenRequest(
        String code,
        String clientId,
        String clientSecret,
        String redirectUri,
        String grantType
) {
}
