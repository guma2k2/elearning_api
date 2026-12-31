package com.backend.elearning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Settings and password requirements do not need Redis, and the lockout is skipped. No Redis runs here (spec 008). */
class LoginSecurityRedisDownTest extends CourseApiTest {

    private static final String PASSWORD = "secret-1";
    private static final String NEW_PASSWORD = "changed-secret";
    private static final String CHANGE_OWN = """
            {"current_password": "%s", "new_password": "%s"}""";

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void preparePasswords() {
        String password = passwordEncoder.encode(PASSWORD);
        transaction.executeWithoutResult(_ -> {
            findStudent(otherStudent).setPassword(password);
            for (String email : new String[] {owner, otherInstructor}) {
                User user = entityManager.find(User.class, staffId(email));
                user.setPassword(password);
                user.setGender(EGender.FEMALE);
                user.setDateOfBirth(LocalDate.EPOCH);
                user.setRole(email.equals(owner) ? ERole.ROLE_ADMIN : ERole.ROLE_INSTRUCTOR);
            }
        });
    }

    /** Other test classes use the same database. */
    @AfterEach
    void deleteSettings() {
        jdbcTemplate.update("delete from setting");
    }

    @Test
    void failuresDoNotLockTheLogin() throws Exception {
        for (int i = 0; i < 11; i++) {
            expectError(login(otherStudent, "mistaken-secret"), "400", ErrorCode.AUTH_ERROR);
        }

        tokenOf(otherStudent, PASSWORD);
    }

    @Test
    void settingsCanBeChangedAndWeakPasswordsAreRefused() throws Exception {
        sendAs(owner, put("/api/v1/admin/settings/password-policy"), """
                {"enabled": true, "min_length": 12, "max_length": 64, "require_uppercase": false,
                 "require_lowercase": false, "require_number": false, "require_special": false}""")
                .andExpect(jsonPath("$.status").value("200"));

        expectError(
                sendAs(otherStudent, put("/api/v1/students/password"), CHANGE_OWN.formatted(PASSWORD, "eleven-char")),
                "400",
                ErrorCode.PASSWORD_POLICY_VIOLATED);
    }

    @Test
    void passwordsCanBeChanged() throws Exception {
        sendAs(otherStudent, put("/api/v1/students/password"), CHANGE_OWN.formatted(PASSWORD, NEW_PASSWORD))
                .andExpect(jsonPath("$.status").value("200"));
        tokenOf(otherStudent, NEW_PASSWORD);

        sendAs(otherInstructor, put("/api/v1/admin/users/password"), CHANGE_OWN.formatted(PASSWORD, NEW_PASSWORD))
                .andExpect(jsonPath("$.status").value("204"));
        tokenOf(otherInstructor, NEW_PASSWORD);

        String email = otherInstructor + "@example.com";
        sendAs(owner, put("/api/v1/admin/users/" + staffId(otherInstructor)), """
                {"email": "%s", "first_name": "New", "last_name": "Name", "password": "from-the-admin",
                 "gender": "FEMALE", "active": true, "day": 1, "month": 1, "year": 1990,
                 "role": "ROLE_INSTRUCTOR"}""".formatted(email))
                .andExpect(jsonPath("$.status").value("200"));
        tokenOf(email, "from-the-admin");
    }

    @Test
    void anAdminIsToldThatUnlockingFailed() throws Exception {
        Long studentId = findStudent(otherStudent).getId();

        expectError(
                sendAs(owner, delete("/api/v1/admin/students/" + studentId + "/login-lock"), ""),
                "400",
                ErrorCode.UNCATEGORIZED);
        expectError(
                sendAs(owner, delete("/api/v1/admin/users/" + staffId(otherInstructor) + "/login-lock"), ""),
                "400",
                ErrorCode.UNCATEGORIZED);
    }

    private Long staffId(String email) {
        return jdbcTemplate.queryForObject("select id from \"user\" where email = ?", Long.class, email);
    }

    private ResultActions login(String email, String password) throws Exception {
        return send(
                post("/api/v1/auth/login").header(SignInSites.HEADER, siteOf(email)), """
                {"email": "%s", "password": "%s"}""".formatted(email, password));
    }

    private String tokenOf(String email, String password) throws Exception {
        return JsonPath.read(
                login(email, password)
                        .andExpect(jsonPath("$.data.token").isNotEmpty())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.data.token");
    }

    private ResultActions sendAs(String email, MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.header("Authorization", "Bearer " + tokenOf(email, PASSWORD)), body);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
