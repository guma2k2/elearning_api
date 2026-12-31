package com.backend.elearning;

import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.internal.mfa.TotpCodes;
import com.backend.elearning.identity.internal.mfa.TotpSecretCipher;
import com.backend.elearning.identity.internal.oauth.GithubOauthClient;
import com.backend.elearning.identity.internal.oauth.GoogleOauthClient;
import com.backend.elearning.identity.internal.oauth.OauthStateCookie;
import com.backend.elearning.identity.internal.oauth.OauthUserInfo;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.TotpSettings;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

/** A student and a staff user with MFA on, on the real database and Redis (spec 007). */
@Import(RedisTestConfig.class)
// Requests are not counted when Redis is too slow, so a slow first connection must not fail these tests.
@TestPropertySource(properties = "spring.data.redis.timeout=10s")
abstract class MfaApiTest extends CourseApiTest {

    protected static final String PASSWORD = "secret-1";
    protected static final String PHONE = "Phone";
    protected static final byte[] SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final String STATE = "state-1";

    @MockitoBean
    private GoogleOauthClient googleClient;

    @MockitoBean
    private GithubOauthClient githubClient;

    @MockitoBean
    protected JavaMailSenderImpl mailSender;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected StringRedisTemplate redisTemplate;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected TotpSecretCipher cipher;

    protected String student;
    protected String staff;

    @BeforeEach
    void saveAccounts() {
        redisTemplate.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
        when(googleClient.provider()).thenReturn(OauthProvider.GOOGLE);
        when(githubClient.provider()).thenReturn(OauthProvider.GITHUB);
        when(mailSender.createMimeMessage()).thenAnswer(_ -> new MimeMessage(Session.getInstance(new Properties())));
        student = otherStudent;
        staff = otherInstructor;
        transaction.executeWithoutResult(_ -> {
            findStudent(student).setPassword(passwordEncoder.encode(PASSWORD));
            User user = findStaff(staff);
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setGender(EGender.FEMALE);
            user.setDateOfBirth(LocalDate.EPOCH);
        });
        turnMfaOn();
    }

    /** Otherwise the email of one test could be sent during the next one. */
    @AfterEach
    void waitForEmails() {
        await().atMost(Duration.ofSeconds(10)).until(() -> jdbcTemplate.queryForObject("""
                                select count(*) from event_publication
                                where event_type like '%MfaEnabledEvent' and status not in ('COMPLETED', 'FAILED')""", Integer.class) == 0);
    }

    protected void turnMfaOn() {
        transaction.executeWithoutResult(_ -> {
            Student savedStudent = findStudent(student);
            savedStudent.setTotp(settings(new AccountRef(AccountType.STUDENT, savedStudent.getId())));
            User savedStaff = findStaff(staff);
            savedStaff.setTotp(settings(new AccountRef(AccountType.STAFF, savedStaff.getId())));
        });
    }

    private TotpSettings settings(AccountRef account) {
        Instant now = Instant.now();
        return new TotpSettings(cipher.encrypt(SECRET, account), now, now, null);
    }

    protected void turnMfaOff() {
        transaction.executeWithoutResult(_ -> {
            findStudent(student).setTotp(null);
            findStaff(staff).setTotp(null);
        });
    }

    /** Every code works once, so a test that needs several would otherwise wait for the next one. */
    protected void forgetUsedCodes() {
        jdbcTemplate.update("update student set totp_last_used_step = null");
        jdbcTemplate.update("update \"user\" set totp_last_used_step = null");
    }

    protected static String currentCode() {
        return codeStepsAway(0);
    }

    protected static String codeStepsAway(long steps) {
        return TotpCodes.codeAt(SECRET, TotpCodes.stepAt(Instant.now()) + steps);
    }

    /** Six digits that no accepted time step has. */
    protected static String wrongCode() {
        return codeStepsAway(1_000);
    }

    protected ResultActions sendLogin(String email) throws Exception {
        return sendLogin(email, PASSWORD);
    }

    protected ResultActions sendLogin(String email, String password) throws Exception {
        return sendLoginOn(siteOf(email), email, password);
    }

    protected ResultActions sendLoginOn(String site, String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .header(SignInSites.HEADER, site)
                .header("User-Agent", "Login browser")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}""".formatted(email, password)));
    }

    protected ResultActions sendSocialLogin(String provider) throws Exception {
        givenSocialUser();
        return mockMvc.perform(post("/api/v1/auth/outbound")
                .header(SignInSites.HEADER, STUDENT_SITE)
                .cookie(new Cookie(OauthStateCookie.NAME, STATE))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"code": "code", "state": "%s", "registration_id": "%s"}""".formatted(STATE, provider)));
    }

    protected ResultActions sendOldGoogleLogin() throws Exception {
        givenSocialUser();
        return mockMvc.perform(post("/api/v1/auth/outbound/authentication")
                .header(SignInSites.HEADER, STUDENT_SITE)
                .param("code", "code"));
    }

    private void givenSocialUser() {
        OauthUserInfo userInfo = new OauthUserInfo(student, true, "A", "B", null);
        when(googleClient.fetchUser(anyString())).thenReturn(userInfo);
        when(githubClient.fetchUser(anyString())).thenReturn(userInfo);
    }

    protected String newChallenge(String email) throws Exception {
        return challengeId(sendLogin(email));
    }

    protected static String challengeId(ResultActions login) throws Exception {
        return JsonPath.read(login.andReturn().getResponse().getContentAsString(), "$.data.challenge_id");
    }

    protected ResultActions verify(String challengeId, String code) throws Exception {
        return sendJson("/api/v1/auth/mfa/verify", PHONE, """
                {"challenge_id": "%s", "code": "%s"}""".formatted(challengeId, code));
    }

    protected ResultActions sendJson(String path, String userAgent, String body) throws Exception {
        return mockMvc.perform(post(path)
                .header("User-Agent", userAgent)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /** The token of a new login, with a code when MFA is on. The code can be used again. */
    protected String logIn(String email) throws Exception {
        String challengeId = newChallenge(email);
        if (challengeId == null) {
            return token(sendLogin(email));
        }
        String token = token(verify(challengeId, currentCode()));
        forgetUsedCodes();
        return token;
    }

    protected ResultActions sendSettings(String token, String action, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/mfa/totp/" + action)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    protected ResultActions confirm(String token, String code) throws Exception {
        return sendSettings(token, "confirm", "{\"code\": \"%s\"}".formatted(code));
    }

    protected ResultActions turnOff(String token, String password, String code) throws Exception {
        return sendSettings(token, "disable", """
                {"current_password": "%s", "code": "%s"}""".formatted(password, code));
    }

    /** Puts the accounts between the setup and its confirmation. */
    protected void waitForConfirmation() {
        jdbcTemplate.update("update student set totp_confirmed_at = null where email = ?", student);
        jdbcTemplate.update("update \"user\" set totp_confirmed_at = null where email = ?", staff);
    }

    protected static String token(ResultActions login) throws Exception {
        return JsonPath.read(
                login.andExpect(jsonPath("$.status").value("200"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.data.token");
    }

    protected ResultActions listSessions(String token) throws Exception {
        return mockMvc.perform(get("/api/v1/sessions").header("Authorization", "Bearer " + token));
    }

    /** The course owner, who has MFA off. */
    protected String logInAsAdmin() throws Exception {
        transaction.executeWithoutResult(_ -> {
            User user = findStaff(owner);
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setGender(EGender.FEMALE);
            user.setDateOfBirth(LocalDate.EPOCH);
            user.setRole(ERole.ROLE_ADMIN);
        });
        return logIn(owner);
    }

    protected ResultActions removeMfa(String token, String email) throws Exception {
        return mockMvc.perform(delete(mfaPath(email)).header("Authorization", "Bearer " + token));
    }

    protected ResultActions removeMfa(String token, String accounts, long id) throws Exception {
        return mockMvc.perform(
                delete("/api/v1/admin/%s/%s/mfa".formatted(accounts, id)).header("Authorization", "Bearer " + token));
    }

    protected String mfaPath(String email) {
        return email.equals(student)
                ? "/api/v1/admin/students/%s/mfa".formatted(findStudent(email).getId())
                : "/api/v1/admin/users/%s/mfa".formatted(findStaff(email).getId());
    }

    protected boolean isMfaOn(String email) {
        return totpColumns(email, "totp_confirmed_at") == 1;
    }

    /** How many of the columns have a value. */
    protected int totpColumns(String email, String columns) {
        return jdbcTemplate.queryForObject("""
                select num_nonnulls(%1$s) from student where email = ?
                union all
                select num_nonnulls(%1$s) from "user" where email = ?""".formatted(columns), Integer.class, email, email);
    }

    protected int sessionsOf(String email) {
        return jdbcTemplate.queryForObject("""
                select count(*) from session s
                left join student a on a.id = s.student_id
                left join "user" u on u.id = s.user_id
                where a.email = ? or u.email = ?""", Integer.class, email, email);
    }
}
