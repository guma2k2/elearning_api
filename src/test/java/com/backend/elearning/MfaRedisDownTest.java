package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.internal.oauth.GoogleOauthClient;
import com.backend.elearning.identity.internal.oauth.OauthUserInfo;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.TotpSettings;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

/** The code is never skipped. No Redis runs in this test (spec 007). */
class MfaRedisDownTest extends CourseApiTest {

    @MockitoBean
    private GoogleOauthClient googleClient;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void turnMfaOnForOneStudent() {
        transaction.executeWithoutResult(_ -> {
            String password = passwordEncoder.encode("secret-1");
            findStudent(enrolledStudent).setPassword(password);
            findStudent(otherStudent).setPassword(password);
            findStudent(otherStudent).setTotp(new TotpSettings("encrypted", Instant.now(), Instant.now(), null));
        });
    }

    @Test
    void onlyAccountsWithoutMfaCanLogIn() throws Exception {
        login(enrolledStudent).andExpect(jsonPath("$.data.token").isNotEmpty());

        expectError(login(otherStudent), "400", ErrorCode.UNCATEGORIZED);
        expectNoSession();
    }

    @Test
    void aGoogleLoginFailsToo() throws Exception {
        when(googleClient.provider()).thenReturn(OauthProvider.GOOGLE);
        when(googleClient.fetchUser("code")).thenReturn(new OauthUserInfo(otherStudent, true, "A", "B", null));

        expectError(
                mockMvc.perform(post("/api/v1/auth/outbound/authentication")
                        .header(SignInSites.HEADER, STUDENT_SITE)
                        .param("code", "code")),
                "400",
                ErrorCode.UNCATEGORIZED);
        expectNoSession();
    }

    @Test
    void aLoginCannotBeFinished() throws Exception {
        expectError(
                send("/api/v1/auth/mfa/verify", "{\"challenge_id\": \"some-id\", \"code\": \"123456\"}"),
                "400",
                ErrorCode.UNCATEGORIZED);
    }

    private void expectNoSession() {
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from session s join student a on a.id = s.student_id where a.email = ?",
                        Integer.class,
                        otherStudent))
                .isZero();
    }

    private ResultActions login(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .header(SignInSites.HEADER, siteOf(email))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "secret-1"}""".formatted(email)));
    }

    private ResultActions send(String path, String body) throws Exception {
        return mockMvc.perform(
                post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
