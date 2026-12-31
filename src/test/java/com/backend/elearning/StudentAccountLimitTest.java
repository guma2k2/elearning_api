package com.backend.elearning;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.setting.SettingGroup;
import com.backend.elearning.common.setting.SettingStore;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.AccountLockout;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Checks with the real limits that public requests cannot use up a student's attempts to change the account. */
@Import(RedisTestConfig.class)
// Requests are not counted when Redis is too slow, so a slow first connection must not fail these tests.
@TestPropertySource(properties = "spring.data.redis.timeout=10s")
class StudentAccountLimitTest extends CourseApiTest {

    private static final int PASSWORD_ATTEMPTS = 10;
    private static final int SENT_CODES = 3;
    private static final int CODE_ATTEMPTS = 5;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SettingStore settingStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String student;

    @BeforeEach
    void saveStudent() {
        student = otherStudent + "@example.com";
        transaction.executeWithoutResult(_ -> {
            var saved = findStudent(otherStudent);
            saved.setEmail(student);
            saved.setPassword(passwordEncoder.encode("secret-1"));
        });
    }

    /** Other test classes use the same database. */
    @AfterEach
    void deleteSettings() {
        jdbcTemplate.update("delete from setting");
    }

    /** The login limit applies only while the lockout is off. */
    @ParameterizedTest
    @ValueSource(strings = {"", "password-change:"})
    void loginsDoNotCountAsPasswordChanges(String prefix) throws Exception {
        settingStore.save(SettingGroup.ACCOUNT_LOCKOUT, new AccountLockout(false, 10, 15, 15), 1L);
        String login = """
                {"email": "%s", "password": "wrong"}""".formatted(prefix + student);
        expectLimit(
                PASSWORD_ATTEMPTS,
                ErrorCode.AUTH_ERROR,
                () -> send(post("/api/v1/auth/login").header(SignInSites.HEADER, STUDENT_SITE), login));

        expectLimit(
                PASSWORD_ATTEMPTS,
                ErrorCode.CURRENT_PASSWORD_INCORRECT,
                () -> sendAsStudent(put("/api/v1/students/password"), """
                        {"current_password": "wrong", "new_password": "secret-2"}"""));
    }

    @Test
    void publicCodeRequestsDoNotCountAsEmailChangeRequests() throws Exception {
        String email = "email-change:" + student;
        expectLimit(
                SENT_CODES,
                ErrorCode.STUDENT_NOT_FOUND,
                () -> mockMvc.perform(post("/api/v1/auth/forgotpassword").param("email", email)));

        // The unchanged email is rejected after it is counted, so no code is sent.
        expectLimit(
                SENT_CODES,
                ErrorCode.BAD_REQUEST,
                () -> sendAsStudent(post("/api/v1/students/email/change-request"), """
                        {"new_email": "%s"}""".formatted(student)));
    }

    @Test
    void publicCodeChecksDoNotCountAsEmailChangeConfirmations() throws Exception {
        String verification = """
                {"email": "email-change:%s", "verification_code": "000000"}""".formatted(student);
        expectLimit(CODE_ATTEMPTS, ErrorCode.STUDENT_NOT_FOUND, () -> send(post("/api/v1/auth/verify"), verification));

        expectLimit(CODE_ATTEMPTS, ErrorCode.INVALID_CODE, () -> sendAsStudent(put("/api/v1/students/email"), """
                {"current_email_code": "000000", "new_email_code": "111111"}"""));
    }

    @Test
    void theLimitIsExplainedInTheLanguageOfTheRequest() throws Exception {
        String body = """
                {"current_email_code": "000000", "new_email_code": "111111"}""";
        expectLimit(CODE_ATTEMPTS, ErrorCode.INVALID_CODE, () -> sendAsStudent(put("/api/v1/students/email"), body));

        sendAsStudent(put("/api/v1/students/email").header(HttpHeaders.ACCEPT_LANGUAGE, "vi"), body)
                .andExpect(jsonPath("$.message")
                        .value(matchesPattern("Quá nhiều yêu cầu\\. Vui lòng thử lại sau \\d+ giây")));
    }

    /** Expects exactly this many answers before the limit is reached. */
    private void expectLimit(int attempts, ErrorCode expected, Callable<ResultActions> request) throws Exception {
        for (int attempt = 0; attempt < attempts; attempt++) {
            expectError(request.call(), "400", expected);
        }
        expectError(request.call(), "429", ErrorCode.TOO_MANY_REQUESTS);
    }

    private ResultActions sendAsStudent(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.with(as(student, "STUDENT")), body);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
