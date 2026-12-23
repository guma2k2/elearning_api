package com.backend.elearning.identity.internal.oauth;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("oauth2")
public record Oauth2Properties(boolean stateCookieSecure, Registration google, Registration github) {

    public record Registration(String clientId, String clientSecret, String redirectUri, List<String> scope) {}
}
