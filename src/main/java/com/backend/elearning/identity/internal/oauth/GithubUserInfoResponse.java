package com.backend.elearning.identity.internal.oauth;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record GithubUserInfoResponse(
        String login,
        String name,
        String avatarUrl
) {
}
