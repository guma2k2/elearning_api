package com.backend.elearning.identity.model;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record ExchangeTokenResponse(
        String accessToken,
        Long expiresIn,
        String refreshToken,
        String scope,
        String tokenType
) {
}
