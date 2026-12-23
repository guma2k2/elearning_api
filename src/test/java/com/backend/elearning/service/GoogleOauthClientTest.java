package com.backend.elearning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.oauth.GoogleOauthClient;
import com.backend.elearning.identity.internal.oauth.Oauth2Properties;
import com.backend.elearning.identity.internal.oauth.Oauth2Properties.Registration;
import com.backend.elearning.identity.internal.oauth.OauthHttpClient;
import com.backend.elearning.identity.internal.oauth.OauthUserInfo;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GoogleOauthClientTest {

    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String USER_URL = "https://openidconnect.googleapis.com/v1/userinfo";

    private MockRestServiceServer server;
    private GoogleOauthClient client;

    @BeforeEach
    void setUp() {
        client = clientWithId("id-1");
    }

    @Test
    void userIsReadWithTheTokenInTheHeader() {
        server.expect(requestTo(TOKEN_URL))
                .andExpect(content().formDataContains(Map.of("code", "code-1", "grant_type", "authorization_code")))
                .andRespond(withSuccess("""
                        {"access_token": "token-1", "expires_in": 3599, "token_type": "Bearer"}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(USER_URL))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-1"))
                .andRespond(withSuccess("""
                        {"sub": "1", "email": "a@example.com", "email_verified": true,
                         "given_name": "Lan", "family_name": "Mai", "picture": "photo"}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.fetchUser("code-1"))
                .isEqualTo(new OauthUserInfo("a@example.com", true, "Mai", "Lan", "photo"));
        server.verify();
    }

    @Test
    void badCodeIsRejected() {
        server.expect(requestTo(TOKEN_URL)).andRespond(withBadRequest());

        assertThatThrownBy(() -> client.fetchUser("used-code"))
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.SOCIAL_LOGIN_FAILED));
    }

    private GoogleOauthClient clientWithId(String clientId) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        Registration registration = new Registration(
                clientId, "test-secret", "http://localhost:5173/authenticate", List.of("one:scope", "two"));
        return new GoogleOauthClient(
                new OauthHttpClient(builder.build()), new Oauth2Properties(true, registration, registration));
    }
}
