package com.backend.elearning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.oauth.GithubOauthClient;
import com.backend.elearning.identity.internal.oauth.Oauth2Properties;
import com.backend.elearning.identity.internal.oauth.Oauth2Properties.Registration;
import com.backend.elearning.identity.internal.oauth.OauthHttpClient;
import com.backend.elearning.identity.internal.oauth.OauthUserInfo;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GithubOauthClientTest {

    private static final String TOKEN_URL = "https://github.com/login/oauth/access_token";
    private static final String USER_URL = "https://api.github.com/user";

    private MockRestServiceServer server;
    private GithubOauthClient client;

    @BeforeEach
    void setUp() {
        client = clientWithId("id-1");
    }

    @Test
    void loginAddressIsEncoded() {
        assertThat(client.buildAuthorizationUrl("state-1"))
                .startsWith("https://github.com/login/oauth/authorize?")
                .contains(
                        "client_id=id-1",
                        "state=state-1",
                        "scope=one%3Ascope%20two",
                        "redirect_uri=http%3A%2F%2Flocalhost%3A5173%2Fauthenticate");
    }

    @Test
    void loginIsUnavailableWithoutAClientId() {
        assertFails(() -> clientWithId("").buildAuthorizationUrl("state-1"), ErrorCode.INVALID_PROVIDER);
    }

    @ParameterizedTest
    @CsvSource({"Mai Thi Lan,Mai Thi,Lan", "Lan,Lan,''", "'',octocat,''"})
    void onlyThePrimaryVerifiedEmailIsUsed(String name, String firstName, String lastName) {
        givenToken();
        givenUser(name);
        givenEmails("""
                [{"email": "old@example.com", "primary": false, "verified": true},
                 {"email": "main@example.com", "primary": true, "verified": true, "visibility": null}]
                """);

        assertThat(client.fetchUser("code-1"))
                .isEqualTo(new OauthUserInfo("main@example.com", true, firstName, lastName, "photo"));
        server.verify();
    }

    @Test
    void unverifiedPrimaryEmailIsNotUsed() {
        givenToken();
        givenUser("Lan");
        givenEmails("""
                [{"email": "main@example.com", "primary": true, "verified": false}]
                """);

        OauthUserInfo user = client.fetchUser("code-1");

        assertThat(user.email()).isNull();
        assertThat(user.emailVerified()).isFalse();
    }

    @Test
    void badCodeIsRejectedEvenWithHttp200() {
        server.expect(requestTo(TOKEN_URL)).andRespond(withSuccess("""
                {"error": "bad_verification_code"}
                """, MediaType.APPLICATION_JSON));

        assertFails(() -> client.fetchUser("used-code"), ErrorCode.SOCIAL_LOGIN_FAILED);
    }

    private void givenToken() {
        server.expect(requestTo(TOKEN_URL))
                .andExpect(header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(content().formDataContains(Map.of("code", "code-1", "client_id", "id-1")))
                .andRespond(withSuccess("""
                        {"access_token": "token-1", "scope": "user:email", "token_type": "bearer"}
                        """, MediaType.APPLICATION_JSON));
    }

    private void givenUser(String name) {
        server.expect(requestTo(USER_URL))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-1"))
                .andRespond(withSuccess("""
                        {"id": 1, "login": "octocat", "name": "%s", "avatar_url": "photo"}
                        """.formatted(name), MediaType.APPLICATION_JSON));
    }

    private void givenEmails(String json) {
        server.expect(requestTo(USER_URL + "/emails")).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private void assertFails(Runnable action, ErrorCode errorCode) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(errorCode));
    }

    private GithubOauthClient clientWithId(String clientId) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        Registration registration = new Registration(
                clientId, "test-secret", "http://localhost:5173/authenticate", List.of("one:scope", "two"));
        return new GithubOauthClient(
                new OauthHttpClient(builder.build()), new Oauth2Properties(true, registration, registration));
    }
}
