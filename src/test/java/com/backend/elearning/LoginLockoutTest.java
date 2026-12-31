package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.internal.oauth.GoogleOauthClient;
import com.backend.elearning.identity.internal.oauth.OauthUserInfo;
import com.backend.elearning.identity.model.AccountLockout;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.Student;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;

/** Repeated failures lock the login of an email (spec 008). */
@ExtendWith(OutputCaptureExtension.class)
class LoginLockoutTest extends LoginSecurityTest {

    private static final String WRONG = "mistaken-secret";
    private static final AccountLockout FIVE_FAILURES = new AccountLockout(true, 5, 15, 10);
    private static final AccountLockout TURNED_OFF = new AccountLockout(false, 5, 15, 15);

    @MockitoSpyBean
    private PasswordEncoder checkedPasswords;

    @MockitoBean
    private GoogleOauthClient googleClient;

    @Test
    void theLastAllowedFailureLocksTheEmail() throws Exception {
        saveLockout(FIVE_FAILURES);
        for (String email : List.of(student, staff, admin)) {
            fail(email, 4);

            expectLocked(login(email, WRONG))
                    .andExpect(jsonPath("$.message").value("Too many failed logins. Try again in 900 seconds"));
            expectLocked(login(email, PASSWORD));
        }
    }

    @Test
    void byDefaultTenFailuresLockTheEmail() throws Exception {
        fail(student, 9);

        expectLocked(login(student, WRONG));
        assertThat(timeLeft(lockKey(student))).isBetween(Duration.ofMinutes(14), Duration.ofMinutes(15));
    }

    @Test
    void anEmailWithoutAnAccountGetsTheSameResponses() throws Exception {
        saveLockout(FIVE_FAILURES);

        List<String> known = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            known.add(content(login(student, WRONG)));
            unknown.add(content(login("nobody@example.com", WRONG)));
        }

        assertThat(unknown).isEqualTo(known);
    }

    @Test
    void attemptsDuringTheLockDoNotExtendIt_andItEndsByItself() throws Exception {
        lock(student);
        redisTemplate.expire(lockKey(student), Duration.ofSeconds(100));

        expectLocked(login(student, WRONG));
        expectLocked(login(student, PASSWORD));

        assertThat(timeLeft(lockKey(student))).isLessThanOrEqualTo(Duration.ofSeconds(100));
        assertThat(redisTemplate.hasKey(failuresKey(student))).isFalse();
        endOf(lockKey(student));
        fail(student, 4);
        expectLoggedIn(login(student, PASSWORD));
    }

    @Test
    void aSuccessfulLoginResetsTheCount() throws Exception {
        saveLockout(FIVE_FAILURES);
        fail(student, 4);
        expectLoggedIn(login(student, PASSWORD));

        fail(student, 4);

        expectLoggedIn(login(student, PASSWORD));
    }

    @Test
    void theCountEndsSomeTimeAfterTheLastFailure() throws Exception {
        saveLockout(FIVE_FAILURES);
        fail(student, 1);
        redisTemplate.expire(failuresKey(student), Duration.ofSeconds(100));
        fail(student, 1);
        assertThat(timeLeft(failuresKey(student))).isBetween(Duration.ofMinutes(9), Duration.ofMinutes(10));
        fail(student, 2);

        endOf(failuresKey(student));

        fail(student, 4);
        expectLocked(login(student, WRONG));
    }

    @Test
    void capitalLettersAndSpacesDoNotStartANewCount() throws Exception {
        saveLockout(FIVE_FAILURES);
        fail(student, 2);
        fail(student.toUpperCase(), 1);
        fail(" " + student + " ", 1);

        expectLocked(login(student.toUpperCase(), WRONG));
        expectLocked(login(student, PASSWORD));
    }

    /** Someone could register the victim's email in other capital letters to reset the count of the real account. */
    @Test
    void theCorrectPasswordOfAnUnverifiedAccountDoesNotResetTheCount() throws Exception {
        saveLockout(FIVE_FAILURES);
        String sameEmail = student.toUpperCase();
        transaction.executeWithoutResult(_ -> entityManager.persist(Student.builder()
                .email(sameEmail)
                .password(passwordEncoder.encode("attacker-secret"))
                .active(false)
                .emailVerified(false)
                .build()));
        fail(student, 3);

        expectError(login(sameEmail, "attacker-secret"), "400", ErrorCode.ACCOUNT_NOT_VERIFIED);

        expectLocked(login(student, WRONG));
        expectLocked(login(sameEmail, "attacker-secret"));
    }

    @Test
    void theCorrectPasswordOfADeactivatedAccountDoesNotResetTheCount() throws Exception {
        saveLockout(FIVE_FAILURES);
        jdbcTemplate.update("update \"user\" set active = false where email = ?", staff);
        fail(staff, 3);

        expectError(login(staff, PASSWORD), "400", ErrorCode.ACCOUNT_DISABLED);

        expectLocked(login(staff, PASSWORD));
    }

    @Test
    void theOldLimitDoesNotApplyWhileLockoutIsOn() throws Exception {
        saveLockout(new AccountLockout(true, 20, 15, 15));

        fail(student, 19);

        expectLocked(login(student, WRONG));
    }

    @Test
    void whileLockoutIsOffLocksAreIgnoredAndTheOldLimitApplies() throws Exception {
        lock(student);
        saveLockout(TURNED_OFF);

        expectLoggedIn(login(student, PASSWORD));

        fail(student, 10);
        expectError(login(student, PASSWORD), "429", ErrorCode.TOO_MANY_REQUESTS);
    }

    @Test
    void aLowerThresholdAppliesToAnExistingCount() throws Exception {
        fail(student, 7);
        saveLockout(FIVE_FAILURES);

        expectLocked(login(student, PASSWORD));
    }

    @Test
    void anExistingLockKeepsItsEnd() throws Exception {
        lock(student);

        saveLockout(new AccountLockout(true, 20, 1440, 1440));

        expectLocked(login(student, PASSWORD));
        assertThat(timeLeft(lockKey(student))).isLessThanOrEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void aLockAffectsOnlyPasswordLogins() throws Exception {
        String token = tokenOf(student);
        lock(student);
        when(googleClient.provider()).thenReturn(OauthProvider.GOOGLE);
        when(googleClient.fetchUser("code")).thenReturn(new OauthUserInfo(student, true, "A", "B", null));

        mockMvc.perform(get("/api/v1/sessions").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.status").value("200"));
        expectLoggedIn(mockMvc.perform(post("/api/v1/auth/outbound/authentication")
                .header(SignInSites.HEADER, STUDENT_SITE)
                .param("code", "code")));
        expectLocked(login(student, PASSWORD));
    }

    @Test
    void aWrongCurrentPasswordDoesNotCount() throws Exception {
        saveLockout(FIVE_FAILURES);
        String token = tokenOf(student);
        for (int i = 0; i < 5; i++) {
            expectError(
                    sendAs(token, put("/api/v1/students/password"), """
                    {"current_password": "%s", "new_password": "secret-2"}""".formatted(WRONG)),
                    "400",
                    ErrorCode.CURRENT_PASSWORD_INCORRECT);
            expectError(
                    sendAs(token, post("/api/v1/mfa/totp/setup"), """
                    {"current_password": "%s"}""".formatted(WRONG)),
                    "400",
                    ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }

        expectLoggedIn(login(student, PASSWORD));
    }

    @Test
    void requestsAtOnceCannotCheckMorePasswordsThanAllowed() throws Exception {
        clearInvocations(checkedPasswords);

        List<Future<ResultActions>> responses = sendAtOnce(Collections.nCopies(50, () -> login(student, WRONG)));

        verify(checkedPasswords, atMost(10)).matches(any(), anyString());
        verify(checkedPasswords, atLeastOnce()).matches(any(), anyString());
        List<String> codes = new ArrayList<>();
        for (Future<ResultActions> response : responses) {
            codes.add(JsonPath.read(content(response.get()), "$.data"));
        }
        // Attempts that are still being checked when the email is locked get account_locked too.
        assertThat(codes)
                .isSubsetOf(ErrorCode.AUTH_ERROR.getCode(), ErrorCode.ACCOUNT_LOCKED.getCode())
                .contains(ErrorCode.ACCOUNT_LOCKED.getCode());
        assertThat(codes.stream().filter(ErrorCode.AUTH_ERROR.getCode()::equals).count())
                .isLessThan(10);
        expectLocked(login(student, PASSWORD));
    }

    @Test
    void noPasswordIsReturnedOrLogged(CapturedOutput output) throws Exception {
        saveLockout(FIVE_FAILURES);
        StringBuilder responses = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            responses.append(content(login(student, WRONG)));
        }

        assertThat(responses.toString()).doesNotContain(WRONG);
        assertThat(output.getAll()).doesNotContain(WRONG);
    }

    private static List<Future<ResultActions>> sendAtOnce(List<Callable<ResultActions>> requests) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return executor.invokeAll(requests);
        }
    }

    private void fail(String email, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            expectError(login(email, WRONG), "400", ErrorCode.AUTH_ERROR);
        }
    }

    private void lock(String email) throws Exception {
        saveLockout(FIVE_FAILURES);
        fail(email, 4);
        expectLocked(login(email, WRONG));
    }

    private ResultActions expectLocked(ResultActions login) throws Exception {
        expectError(login, "429", ErrorCode.ACCOUNT_LOCKED);
        return login;
    }

    private Duration timeLeft(String key) {
        return Duration.ofSeconds(redisTemplate.getExpire(key));
    }

    /** What Redis does when the time is over. */
    private void endOf(String key) {
        assertThat(redisTemplate.delete(key)).isTrue();
    }

    private static String lockKey(String email) {
        return "elearning:login-lock:" + email;
    }

    private static String failuresKey(String email) {
        return "elearning:login-fail:" + email;
    }
}
