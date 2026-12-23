package com.backend.elearning.identity.internal.oauth;

import com.backend.elearning.identity.model.OauthProvider;
import java.util.Arrays;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class GithubOauthClient implements OauthClient {

    static final String AUTHORIZATION_URL = "https://github.com/login/oauth/authorize";
    static final String TOKEN_URL = "https://github.com/login/oauth/access_token";
    static final String USER_INFO_URL = "https://api.github.com/user";
    static final String EMAILS_URL = "https://api.github.com/user/emails";

    OauthHttpClient oauthHttpClient;
    Oauth2Properties properties;

    @Override
    public OauthProvider provider() {
        return OauthProvider.GITHUB;
    }

    @Override
    public String buildAuthorizationUrl(String state) {
        return oauthHttpClient.buildAuthorizationUrl(provider(), AUTHORIZATION_URL, properties.github(), state);
    }

    @Override
    public OauthUserInfo fetchUser(String code) {
        String accessToken = oauthHttpClient.exchangeCodeForToken(provider(), TOKEN_URL, properties.github(), code);
        GithubUserInfoResponse user =
                oauthHttpClient.get(provider(), USER_INFO_URL, accessToken, GithubUserInfoResponse.class);
        // The email in the public profile can be missing, so the account's own list is used.
        GithubEmailResponse[] emails =
                oauthHttpClient.get(provider(), EMAILS_URL, accessToken, GithubEmailResponse[].class);
        String email = Arrays.stream(emails)
                .filter(candidate -> candidate.primary() && candidate.verified())
                .map(GithubEmailResponse::email)
                .findFirst()
                .orElse(null);
        String name = user.name() == null || user.name().isBlank()
                ? user.login()
                : user.name().strip();
        int split = name.lastIndexOf(' ');
        String firstName = split < 0 ? name : name.substring(0, split).strip();
        String lastName = split < 0 ? "" : name.substring(split + 1);
        return new OauthUserInfo(email, email != null, firstName, lastName, user.avatarUrl());
    }
}
