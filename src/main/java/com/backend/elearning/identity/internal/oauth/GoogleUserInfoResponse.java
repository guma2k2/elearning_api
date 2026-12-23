package com.backend.elearning.identity.internal.oauth;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record GoogleUserInfoResponse(
        String email,
        boolean emailVerified,
        String givenName,
        String familyName,
        String picture
) {
}
