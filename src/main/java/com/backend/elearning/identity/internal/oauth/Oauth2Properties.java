package com.backend.elearning.identity.internal.oauth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties("oauth2")
public record Oauth2Properties(
        boolean stateCookieSecure,
        Registration google,
        Registration github
) {

    public record Registration(
            String clientId,
            String clientSecret,
            String redirectUri,
            List<String> scope
    ) {
    }
}
