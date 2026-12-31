package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.EmailChangeStore;
import com.backend.elearning.identity.internal.PasswordResetTokenStore;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.internal.mfa.MfaChallengeStore;
import com.backend.elearning.identity.model.PendingEmailChange;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;

/** An account with MFA on gets no token before it sends a code (spec 007). */
@ExtendWith(OutputCaptureExtension.class)
class MfaLoginTest extends MfaApiTest {

    private static final int CODE_ATTEMPTS = 5;

    @MockitoSpyBean
    private MfaChallengeStore challengeStore;

    @Autowired
    private EmailChangeStore emailChangeStore;

    @Autowired
    private PasswordResetTokenStore passwordResetTokenStore;

    @Test
    void everyKindOfLoginReturnsAChallengeInsteadOfAToken() throws Exception {
        for (ResultActions login : List.of(
                sendLogin(student),
                sendLogin(staff),
                sendSocialLogin("google"),
                sendSocialLogin("github"),
                sendOldGoogleLogin())) {
            login.andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.mfa_required").value(true))
                    .andExpect(jsonPath("$.data.challenge_id").isNotEmpty())
                    .andExpect(jsonPath("$.data.token").value(nullValue()))
                    .andExpect(jsonPath("$.data.user").value(nullValue()))
                    .andExpect(jsonPath("$.data.length()").value(4));
        }
        assertThat(sessionsOf(student)).isZero();
        assertThat(sessionsOf(staff)).isZero();
    }

    @Test
    void aCorrectCodeCreatesOneSessionThatWorks(CapturedOutput output) throws Exception {
        for (String email : List.of(student, staff)) {
            String challengeId = newChallenge(email);

            String token = token(verify(challengeId, currentCode())
                    .andExpect(jsonPath("$.data.user.email").value(email))
                    .andExpect(jsonPath("$.data.mfa_required").value(false))
                    .andExpect(jsonPath("$.data.challenge_id").value(nullValue())));

            listSessions(token)
                    .andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].user_agent").value(PHONE));
            assertThat(output).doesNotContain(challengeId);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"google", "github"})
    void aSocialLoginIsFinishedWithACode(String provider) throws Exception {
        String challengeId = challengeId(sendSocialLogin(provider));

        listSessions(token(verify(challengeId, currentCode())))
                .andExpect(jsonPath("$.status").value("200"));
    }

    @Test
    void loginsWithoutMfaWorkAsBefore() throws Exception {
        turnMfaOff();

        for (ResultActions login :
                List.of(sendLogin(student), sendLogin(staff), sendSocialLogin("github"), sendOldGoogleLogin())) {
            expectNoChallenge(login).andExpect(jsonPath("$.data.token").isNotEmpty());
        }
    }

    /** Otherwise the challenge would tell that the password is correct (spec 020, rule 8). */
    @Test
    void onTheWrongSiteThereIsNoChallenge() throws Exception {
        clearInvocations(challengeStore);

        expectError(sendLoginOn(INSTRUCTOR_SITE, student, PASSWORD), "400", ErrorCode.AUTH_ERROR);
        expectError(sendLoginOn(STUDENT_SITE, staff, PASSWORD), "400", ErrorCode.AUTH_ERROR);

        verifyNoInteractions(challengeStore);
    }

    @Test
    void aSetupThatIsNotConfirmedDoesNotAskForACode() throws Exception {
        jdbcTemplate.update("update student set totp_confirmed_at = null where email = ?", student);

        expectNoChallenge(sendLogin(student)).andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    void otherResponsesOfTheSameFormatHaveNoChallenge() throws Exception {
        expectNoChallenge(mockMvc.perform(post("/api/v1/auth/register")
                        .header(SignInSites.HEADER, STUDENT_SITE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "new-%s@example.com", "password": "secret-1", "first_name": "A", "last_name": "B"}""".formatted(student))))
                .andExpect(jsonPath("$.data.token").value(nullValue()));

        String token = token(verify(newChallenge(student), currentCode()));
        String changed = token(expectNoChallenge(sendAs(token, "/api/v1/students/password", """
                {"current_password": "%s", "new_password": "secret-2"}""".formatted(PASSWORD))));
        String newEmail = "changed-" + student;
        emailChangeStore.save(findStudent(student).getId(), new PendingEmailChange("111111", "222222", newEmail));
        expectNoChallenge(sendAs(changed, "/api/v1/students/email", """
                        {"current_email_code": "111111", "new_email_code": "222222"}"""))
                .andExpect(jsonPath("$.data.token").isNotEmpty());
        assertThat(isMfaOn(newEmail)).isTrue();
    }

    @Test
    void aPasswordResetKeepsMfaOn() throws Exception {
        String resetToken = passwordResetTokenStore.issue(student);
        mockMvc.perform(put("/api/v1/auth/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "secret-2"}""".formatted(resetToken)))
                .andExpect(jsonPath("$.status").value("204"));

        ResultActions login = sendLogin(student, "secret-2")
                .andExpect(jsonPath("$.data.mfa_required").value(true))
                .andExpect(jsonPath("$.data.token").value(nullValue()));

        token(verify(challengeId(login), currentCode()));
    }

    @Test
    void aChallengeIsNotAToken() throws Exception {
        expectError(listSessions(newChallenge(student)), "401", ErrorCode.INVALID_TOKEN);
    }

    @Test
    void unknownUsedAndExpiredChallengesAreRefused() throws Exception {
        expectError(verify("unknown", currentCode()), "400", ErrorCode.MFA_CHALLENGE_EXPIRED);

        String used = newChallenge(student);
        token(verify(used, currentCode()));
        forgetUsedCodes();
        expectError(verify(used, currentCode()), "400", ErrorCode.MFA_CHALLENGE_EXPIRED);

        String expired = newChallenge(student);
        redisTemplate.delete("elearning:mfa-challenge:" + expired);
        expectError(verify(expired, currentCode()), "400", ErrorCode.MFA_CHALLENGE_EXPIRED);
        assertThat(sessionsOf(student)).isEqualTo(1);
    }

    @Test
    void aChallengeStillWorksAfterAWrongCode() throws Exception {
        String challengeId = newChallenge(student);

        expectError(verify(challengeId, wrongCode()), "400", ErrorCode.INVALID_CODE);
        assertThat(sessionsOf(student)).isZero();

        token(verify(challengeId, currentCode()));
    }

    @Test
    void aCodeWorksOnlyOnce() throws Exception {
        String code = currentCode();
        token(verify(newChallenge(student), code));

        expectError(verify(newChallenge(student), code), "400", ErrorCode.INVALID_CODE);
        assertThat(sessionsOf(student)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
        "password = 'changed', AUTH_ERROR",
        "email = 'changed-' || email, AUTH_ERROR",
        "active = false, ACCOUNT_DISABLED",
        "totp_confirmed_at = null, MFA_CHALLENGE_EXPIRED"
    })
    void aChallengeFromBeforeAChangeIsRefused(String change, ErrorCode expected) throws Exception {
        String studentChallenge = newChallenge(student);
        String staffChallenge = newChallenge(staff);
        jdbcTemplate.update("update student set " + change + " where email = ?", student);
        jdbcTemplate.update("update \"user\" set " + change + " where email = ?", staff);

        expectError(verify(studentChallenge, currentCode()), "400", expected);
        expectError(verify(staffChallenge, currentCode()), "400", expected);
        assertThat(sessionsOf(student) + sessionsOf("changed-" + student)).isZero();
        assertThat(sessionsOf(staff) + sessionsOf("changed-" + staff)).isZero();
    }

    @Test
    void aChallengeFromBeforeMfaWasTurnedOffAndOnAgainIsRefused() throws Exception {
        String challengeId = newChallenge(student);
        turnMfaOff();
        turnMfaOn();

        expectError(verify(challengeId, currentCode()), "400", ErrorCode.MFA_CHALLENGE_EXPIRED);
    }

    @Test
    void aChallengeOfADeletedStaffUserIsRefused() throws Exception {
        String challengeId = newChallenge(staff);
        jdbcTemplate.update("delete from \"user\" where email = ?", staff);

        expectError(verify(challengeId, currentCode()), "400", ErrorCode.AUTH_ERROR);
    }

    @Test
    void aSocialLoginDoesNotDependOnThePassword() throws Exception {
        String challengeId = challengeId(sendSocialLogin("google"));
        jdbcTemplate.update("update student set password = 'changed' where email = ?", student);

        token(verify(challengeId, currentCode()));
    }

    @Test
    void invalidRequestsAreRefusedAndNotCounted() throws Exception {
        String challengeId = newChallenge(student);
        String code = currentCode();

        for (String body : List.of(
                "{\"challenge_id\": \"%s\"}".formatted(challengeId),
                "{\"challenge_id\": \"%s\", \"code\": \"\"}".formatted(challengeId),
                "{\"challenge_id\": \"%s\", \"code\": \"12345\"}".formatted(challengeId),
                "{\"challenge_id\": \"%s\", \"code\": \"1234567\"}".formatted(challengeId),
                "{\"challenge_id\": \"%s\", \"code\": \"12345a\"}".formatted(challengeId),
                "{\"code\": \"%s\"}".formatted(code),
                "{\"challenge_id\": \" \", \"code\": \"%s\"}".formatted(code))) {
            expectError(sendJson("/api/v1/auth/mfa/verify", PHONE, body), "400", ErrorCode.BAD_REQUEST);
        }

        token(verify(challengeId, code));
    }

    @Test
    void wrongCodesAreLimitedPerAccountAndNotPerChallenge() throws Exception {
        for (int attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
            expectError(verify(newChallenge(student), wrongCode()), "400", ErrorCode.INVALID_CODE);
        }

        expectError(verify(newChallenge(student), wrongCode()), "429", ErrorCode.TOO_MANY_REQUESTS);
        expectError(verify(newChallenge(student), currentCode()), "429", ErrorCode.TOO_MANY_REQUESTS);
        assertThat(sessionsOf(student)).isZero();
    }

    @Test
    void aStudentAndAStaffUserWithTheSameIdAreCountedSeparately() throws Exception {
        long sameId = ThreadLocalRandom.current().nextLong(1_000_000_000, Long.MAX_VALUE);
        jdbcTemplate.update("update student set id = ? where email = ?", sameId, student);
        jdbcTemplate.update("update \"user\" set id = ? where email = ?", sameId, staff);
        turnMfaOn();
        for (int attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
            verify(newChallenge(student), wrongCode());
        }
        expectError(verify(newChallenge(student), currentCode()), "429", ErrorCode.TOO_MANY_REQUESTS);

        token(verify(newChallenge(staff), currentCode()));
    }

    @Test
    void aSuccessfulLoginResetsTheLimit() throws Exception {
        for (int attempt = 1; attempt < CODE_ATTEMPTS; attempt++) {
            verify(newChallenge(student), wrongCode());
        }
        token(verify(newChallenge(student), currentCode()));

        for (int attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
            expectError(verify(newChallenge(student), wrongCode()), "400", ErrorCode.INVALID_CODE);
        }
    }

    @Test
    void aSecretThatCannotBeDecryptedFailsTheLogin() throws Exception {
        String challengeId = newChallenge(student);
        jdbcTemplate.update("update student set totp_secret_encrypted = 'damaged' where email = ?", student);

        expectError(verify(challengeId, currentCode()), "400", ErrorCode.UNCATEGORIZED);
        assertThat(sessionsOf(student)).isZero();
    }

    private static ResultActions expectNoChallenge(ResultActions response) throws Exception {
        return response.andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.mfa_required").value(false))
                .andExpect(jsonPath("$.data.challenge_id").value(nullValue()));
    }

    private ResultActions sendAs(String token, String path, String body) throws Exception {
        return mockMvc.perform(put(path)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
