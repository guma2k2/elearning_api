package com.backend.elearning.identity.model;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record OutboundUserResponse(
        String email,
        String givenName,
        String familyName,
        String picture
) {
}
