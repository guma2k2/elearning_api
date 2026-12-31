package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.internal.oauth.GoogleOauthClient;
import com.backend.elearning.identity.internal.oauth.OauthStateCookie;
import com.backend.elearning.identity.internal.oauth.OauthUserInfo;
import com.backend.elearning.identity.model.AccountLockout;
import com.backend.elearning.identity.model.OauthProvider;
import jakarta.mail.internet.MimeMessage;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Each site signs in only its own kind of account (spec 020). */
class SignInSiteTest extends LoginSecurityTest {

    private static final String WRONG = "mistaken-secret";
    private static final String NEW_EMAIL = "new-student@example.com";
    private static final String STATE = "state-1";
    private static final List<String> SITES = List.of(STUDENT_SITE, INSTRUCTOR_SITE, ADMIN_SITE);

    @MockitoSpyBean
    private PasswordEncoder checkedPasswords;

    @MockitoBean
    private GoogleOauthClient googleClient;

    @Test
    void accountsCanLogInOnlyOnTheirOwnSite() throws Exception {
        for (String email : List.of(student, staff, admin)) {
            for (String site : SITES) {
                ResultActions login = loginOn(site, email, PASSWORD);
                if (site.equals(siteOf(email))) {
                    expectLoggedIn(login);
                } else {
                    expectError(login, "400", ErrorCode.AUTH_ERROR);
                }
            }
        }
    }

    @Test
    void theWrongSiteAnswersAsIfTheAccountDidNotExist() throws Exception {
        String unknown = content(loginOn(INSTRUCTOR_SITE, "nobody@example.com", PASSWORD));

        assertThat(content(loginOn(INSTRUCTOR_SITE, student, PASSWORD))).isEqualTo(unknown);
        assertThat(content(loginOn(INSTRUCTOR_SITE, student, WRONG))).isEqualTo(unknown);
    }

    @Test
    void theWrongSiteDoesNotTellThatAnAccountIsInactive() throws Exception {
        jdbcTemplate.update("update \"user\" set active = false where email = ?", staff);
        jdbcTemplate.update("update student set active = false, email_verified = false where email = ?", student);

        expectError(loginOn(STUDENT_SITE, staff, PASSWORD), "400", ErrorCode.AUTH_ERROR);
        expectError(loginOn(INSTRUCTOR_SITE, student, PASSWORD), "400", ErrorCode.AUTH_ERROR);
        expectError(login(staff, PASSWORD), "400", ErrorCode.ACCOUNT_DISABLED);
        expectError(login(student, PASSWORD), "400", ErrorCode.ACCOUNT_NOT_VERIFIED);
    }

    @Test
    void everySiteSharesTheCountAndTheLock() throws Exception {
        saveLockout(new AccountLockout(true, 3, 15, 15));

        expectError(loginOn(INSTRUCTOR_SITE, student, PASSWORD), "400", ErrorCode.AUTH_ERROR);
        expectError(loginOn(ADMIN_SITE, student, PASSWORD), "400", ErrorCode.AUTH_ERROR);
        expectError(loginOn(STUDENT_SITE, student, WRONG), "429", ErrorCode.ACCOUNT_LOCKED);

        for (String site : SITES) {
            expectError(loginOn(site, student, PASSWORD), "429", ErrorCode.ACCOUNT_LOCKED);
        }
    }

    @Test
    void everyEndpointNeedsAKnownSite() throws Exception {
        for (MockHttpServletRequestBuilder request : signInRequests()) {
            expectError(mockMvc.perform(request), "400", ErrorCode.INVALID_SITE);
        }
        for (String site : List.of("", "http://localhost:3001", "https://localhost:3000")) {
            for (MockHttpServletRequestBuilder request : signInRequests()) {
                expectError(mockMvc.perform(request.header(SignInSites.HEADER, site)), "400", ErrorCode.INVALID_SITE);
            }
        }
        verify(googleClient, never()).fetchUser(anyString());
    }

    @Test
    void anUnknownSiteUsesUpNoAttemptAndNoCodeRequest() throws Exception {
        saveLockout(new AccountLockout(true, 3, 15, 15));
        for (int i = 0; i < 5; i++) {
            expectError(loginOn("http://unknown", student, WRONG), "400", ErrorCode.INVALID_SITE);
            expectError(registerOn("http://unknown", NEW_EMAIL), "400", ErrorCode.INVALID_SITE);
            expectError(registerOn(INSTRUCTOR_SITE, NEW_EMAIL), "403", ErrorCode.UNAUTHORIZED);
        }
        verify(mailSender, never()).send(any(MimeMessage.class));

        expectLoggedIn(login(student, PASSWORD));
        registerOn(STUDENT_SITE, "unused-" + student)
                .andExpect(jsonPath("$.status").value("200"));
        registerOn(STUDENT_SITE, NEW_EMAIL).andExpect(jsonPath("$.status").value("200"));
        jdbcTemplate.update("delete from student where email = ?", NEW_EMAIL);
    }

    @ParameterizedTest
    @ValueSource(strings = {INSTRUCTOR_SITE, ADMIN_SITE})
    void nobodyCanRegisterOnAStaffSite(String site) throws Exception {
        for (String email : List.of(NEW_EMAIL, student, staff)) {
            expectError(registerOn(site, email), "403", ErrorCode.UNAUTHORIZED);
        }

        expectNoStudent(NEW_EMAIL);
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {INSTRUCTOR_SITE, ADMIN_SITE})
    void socialLoginIsRefusedOnAStaffSite(String site) throws Exception {
        givenGoogleUser(NEW_EMAIL);

        for (MockHttpServletRequestBuilder request : socialLoginRequests()) {
            expectError(
                    mockMvc.perform(request.header(SignInSites.HEADER, site)),
                    "400",
                    ErrorCode.STAFF_PASSWORD_LOGIN_REQUIRED);
        }

        verify(googleClient, never()).fetchUser(anyString());
        expectNoStudent(NEW_EMAIL);
    }

    @Test
    void socialLoginWorksOnTheStudentSite() throws Exception {
        givenGoogleUser(student);

        for (MockHttpServletRequestBuilder request : socialLoginRequests()) {
            mockMvc.perform(request.header(SignInSites.HEADER, STUDENT_SITE))
                    .andExpect(jsonPath("$.status").value("200"));
        }
    }

    @Test
    void theErrorIsInTheLanguageOfTheRequest() throws Exception {
        mockMvc.perform(oldGoogleLogin().header(HttpHeaders.ACCEPT_LANGUAGE, "vi"))
                .andExpect(jsonPath("$.message").value("Không nhận ra website này"));
    }

    @Test
    void requestsAtOnceOnAllSitesCheckNoMorePasswordsThanAllowed() throws Exception {
        saveLockout(new AccountLockout(true, 5, 15, 15));
        clearInvocations(checkedPasswords);
        List<Callable<ResultActions>> logins = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            SITES.forEach(site -> logins.add(() -> loginOn(site, student, WRONG)));
        }

        sendAtOnce(logins);

        verify(checkedPasswords, atMost(5)).matches(any(), anyString());
        expectError(login(student, PASSWORD), "429", ErrorCode.ACCOUNT_LOCKED);
    }

    @Test
    void theRightAndTheWrongSiteAtOnceCreateOneSession() throws Exception {
        List<Future<ResultActions>> logins = sendAtOnce(List.of(
                () -> loginOn(STUDENT_SITE, student, PASSWORD), () -> loginOn(INSTRUCTOR_SITE, student, PASSWORD)));

        expectLoggedIn(logins.getFirst().get());
        expectError(logins.getLast().get(), "400", ErrorCode.AUTH_ERROR);
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from session where student_id = ?", Integer.class, studentId(student)))
                .isEqualTo(1);
    }

    private static List<Future<ResultActions>> sendAtOnce(List<Callable<ResultActions>> requests) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return executor.invokeAll(requests);
        }
    }

    private List<MockHttpServletRequestBuilder> signInRequests() {
        List<MockHttpServletRequestBuilder> requests = new ArrayList<>(socialLoginRequests());
        requests.add(withJson(post("/api/v1/auth/login"), """
                {"email": "%s", "password": "%s"}""".formatted(student, PASSWORD)));
        requests.add(withJson(post("/api/v1/auth/register"), registration(NEW_EMAIL)));
        return requests;
    }

    private static List<MockHttpServletRequestBuilder> socialLoginRequests() {
        return List.of(
                get("/api/v1/auth/social-login/google"),
                withJson(post("/api/v1/auth/outbound").cookie(new Cookie(OauthStateCookie.NAME, STATE)), """
                        {"code": "code", "state": "%s", "registration_id": "google"}""".formatted(
                                STATE)),
                oldGoogleLogin());
    }

    private static MockHttpServletRequestBuilder oldGoogleLogin() {
        return post("/api/v1/auth/outbound/authentication").param("code", "code");
    }

    private static MockHttpServletRequestBuilder withJson(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private ResultActions registerOn(String site, String email) throws Exception {
        return send(post("/api/v1/auth/register").header(SignInSites.HEADER, site), registration(email));
    }

    private static String registration(String email) {
        return """
                {"email": "%s", "password": "Secret-123", "first_name": "An", "last_name": "Le"}""".formatted(email);
    }

    private void givenGoogleUser(String email) {
        when(googleClient.provider()).thenReturn(OauthProvider.GOOGLE);
        when(googleClient.buildAuthorizationUrl(anyString())).thenReturn("https://login");
        when(googleClient.fetchUser("code")).thenReturn(new OauthUserInfo(email, true, "A", "B", null));
    }

    private void expectNoStudent(String email) {
        assertThat(jdbcTemplate.queryForObject("select count(*) from student where email = ?", Integer.class, email))
                .isZero();
    }
}
