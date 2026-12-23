package com.backend.elearning.identity.internal.oauth;

import com.backend.elearning.identity.model.OauthProvider;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class GoogleOauthClient implements OauthClient {

    static final String AUTHORIZATION_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    static final String USER_INFO_URL = "https://openidconnect.googleapis.com/v1/userinfo";

    OauthHttpClient oauthHttpClient;
    Oauth2Properties properties;

    @Override
    public OauthProvider provider() {
        return OauthProvider.GOOGLE;
    }

    @Override
    public String buildAuthorizationUrl(String state) {
        return oauthHttpClient.buildAuthorizationUrl(provider(), AUTHORIZATION_URL, properties.google(), state);
    }

    @Override
    public OauthUserInfo fetchUser(String code) {
        String accessToken = oauthHttpClient.exchangeCodeForToken(provider(), TOKEN_URL, properties.google(), code);
        GoogleUserInfoResponse user =
                oauthHttpClient.get(provider(), USER_INFO_URL, accessToken, GoogleUserInfoResponse.class);
        return new OauthUserInfo(
                user.email(), user.emailVerified(), user.familyName(), user.givenName(), user.picture());
    }
}
