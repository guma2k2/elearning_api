package com.backend.elearning.identity.internal.oauth;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.oauth.Oauth2Properties.Registration;
import com.backend.elearning.identity.model.OauthProvider;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

/** The OAuth2 steps that are the same for every provider. */
@Component
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class OauthHttpClient {

    static final String GRANT_TYPE = "authorization_code";

    RestClient restClient;

    public String buildAuthorizationUrl(OauthProvider provider, String url, Registration registration, String state) {
        if (registration.clientId().isBlank()) {
            throw new ApplicationException(ErrorCode.INVALID_PROVIDER, provider);
        }
        return UriComponentsBuilder.fromUriString(url)
                .queryParam("client_id", "{clientId}")
                .queryParam("redirect_uri", "{redirectUri}")
                .queryParam("response_type", "code")
                .queryParam("scope", "{scope}")
                .queryParam("state", "{state}")
                .encode()
                .buildAndExpand(Map.of(
                        "clientId", registration.clientId(),
                        "redirectUri", registration.redirectUri(),
                        "scope", String.join(" ", registration.scope()),
                        "state", state))
                .toUriString();
    }

    public String exchangeCodeForToken(OauthProvider provider, String url, Registration registration, String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", registration.clientId());
        form.add("client_secret", registration.clientSecret());
        form.add("redirect_uri", registration.redirectUri());
        form.add("grant_type", GRANT_TYPE);
        try {
            OauthTokenResponse response = restClient
                    .post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(OauthTokenResponse.class);
            // GitHub answers a bad code with HTTP 200 and an error body that has no token.
            if (response == null || response.accessToken() == null) {
                throw new ApplicationException(ErrorCode.SOCIAL_LOGIN_FAILED, provider);
            }
            return response.accessToken();
        } catch (RestClientException ex) {
            throw loginFailed(provider, ex);
        }
    }

    public <T> T get(OauthProvider provider, String url, String accessToken, Class<T> responseType) {
        try {
            T response = restClient
                    .get()
                    .uri(url)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .body(responseType);
            if (response == null) {
                throw new ApplicationException(ErrorCode.SOCIAL_LOGIN_FAILED, provider);
            }
            return response;
        } catch (RestClientException ex) {
            throw loginFailed(provider, ex);
        }
    }

    private ApplicationException loginFailed(OauthProvider provider, RestClientException ex) {
        log.warn("{} login failed: {}", provider, ex.getMessage());
        return new ApplicationException(ErrorCode.SOCIAL_LOGIN_FAILED, provider);
    }
}
