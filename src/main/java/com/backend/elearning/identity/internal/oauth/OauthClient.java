package com.backend.elearning.identity.internal.oauth;

import com.backend.elearning.identity.model.OauthProvider;

public interface OauthClient {

    OauthProvider provider();

    String buildAuthorizationUrl(String state);

    OauthUserInfo fetchUser(String code);
}
