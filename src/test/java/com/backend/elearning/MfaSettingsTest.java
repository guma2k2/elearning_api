package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.mfa.Base32Encoder;
import com.backend.elearning.identity.internal.mfa.TotpCodes;
import com.backend.elearning.identity.model.ERole;
import com.jayway.jsonpath.JsonPath;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.test.web.servlet.ResultActions;

/** Students and staff turn MFA on and off for themselves (spec 007). */
@ExtendWith(OutputCaptureExtension.class)
class MfaSettingsTest extends MfaApiTest {

    private static final int ATTEMPTS = 5;
    private static final String ALL_COLUMNS =
            "totp_secret_encrypted, totp_setup_started_at, totp_confirmed_at, totp_last_used_step";

    @ParameterizedTest
    @EnumSource(ERole.class)
    void everyAccountCanTurnMfaOn(ERole role, CapturedOutput output) throws Exception {
        turnMfaOff();
        String email = role == ERole.ROLE_STUDENT ? student : staff;
        if (role != ERole.ROLE_STUDENT) {
            transaction.executeWithoutResult(_ -> findStaff(staff).setRole(role));
        }
        String token = logIn(email);
        String otherToken = logIn(email);
        expectStatus(token, false);

        String secret = startSetup(token);
        expectStatus(token, false);
        logIn(email);
        String code = codeOf(email, 0);
        expectDone(confirm(token, code));

        expectStatus(token, true);
        expectError(listSessions(otherToken), "401", ErrorCode.INVALID_TOKEN);
        listSessions(token).andExpect(jsonPath("$.data.length()").value(1));
        String challengeId = newChallenge(email);
        expectError(verify(challengeId, code), "400", ErrorCode.INVALID_CODE);
        token(verify(challengeId, codeOf(email, 1)));
        assertThat(output).doesNotContain(secret);
    }

    @Test
    void theSetupReturnsWhatAnAuthenticatorAppNeeds() throws Exception {
        turnMfaOff();
        String email = "an+app-" + student + "@example.com";
        jdbcTemplate.update("update student set email = ? where email = ?", email, student);

        ResultActions setup = setUp(logIn(email), PASSWORD);

        String secret = Base32Encoder.encode(savedSecret(email));
        assertThat(secret).hasSize(32);
        setup.andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data.secret").value(secret))
                .andExpect(jsonPath("$.data.otpauth_uri")
                        .value("otpauth://totp/Elearning:an%%2Bapp-%s%%40example.com?secret=%s&issuer=Elearning"
                                .formatted(student, secret)));
    }

    @Test
    void aSetupWithAWrongPasswordSavesNothing() throws Exception {
        turnMfaOff();

        expectError(setUp(logIn(student), "wrong"), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);

        assertThat(totpColumns(student, ALL_COLUMNS)).isZero();
    }

    @Test
    void aSecondSetupReplacesTheSecret() throws Exception {
        turnMfaOff();
        String token = logIn(student);
        startSetup(token);
        String oldCode = codeOf(student, 0);

        startSetup(token);

        expectError(confirm(token, oldCode), "400", ErrorCode.INVALID_CODE);
        assertThat(isMfaOn(student)).isFalse();
        expectDone(confirm(token, codeOf(student, 0)));
    }

    @Test
    void aSetupIsRefusedWhileMfaIsOn() throws Exception {
        String token = logIn(student);

        // More than the limit, because these requests are not counted.
        for (int request = 0; request <= ATTEMPTS; request++) {
            expectError(setUp(token, "wrong"), "400", ErrorCode.MFA_ALREADY_ENABLED);
            expectError(confirm(token, wrongCode()), "400", ErrorCode.MFA_ALREADY_ENABLED);
        }

        token(verify(newChallenge(student), currentCode()));
    }

    @Test
    void aConfirmationNeedsASetup() throws Exception {
        turnMfaOff();
        String token = logIn(student);

        for (int request = 0; request <= ATTEMPTS; request++) {
            expectError(confirm(token, currentCode()), "400", ErrorCode.MFA_NOT_ENABLED);
        }

        startSetup(token);
        expectDone(confirm(token, codeOf(student, 0)));
    }

    @Test
    void aSetupExpiresAfterFifteenMinutes() throws Exception {
        turnMfaOff();
        String token = logIn(student);
        startSetup(token);
        startedMinutesAgo(16);

        expectError(confirm(token, codeOf(student, 0)), "400", ErrorCode.MFA_NOT_ENABLED);
        assertThat(isMfaOn(student)).isFalse();

        startSetup(token);
        startedMinutesAgo(14);
        expectDone(confirm(token, codeOf(student, 0)));
    }

    @Test
    void turningOffNeedsThePasswordAndANewCode() throws Exception {
        String token = logIn(student);
        String otherToken = logIn(student);

        expectError(turnOff(token, "wrong", wrongCode()), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
        expectError(turnOff(token, PASSWORD, wrongCode()), "400", ErrorCode.INVALID_CODE);
        String used = currentCode();
        token(verify(newChallenge(student), used));
        expectError(turnOff(token, PASSWORD, used), "400", ErrorCode.INVALID_CODE);
        expectStatus(token, true);

        expectDone(turnOff(token, PASSWORD, codeStepsAway(1)));

        assertThat(totpColumns(student, ALL_COLUMNS)).isZero();
        expectStatus(token, false);
        expectStatus(otherToken, false);
        logIn(student);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void onlyMfaThatIsOnCanBeTurnedOff(boolean setupStarted) throws Exception {
        if (setupStarted) {
            waitForConfirmation();
        } else {
            turnMfaOff();
        }
        String token = logIn(student);

        for (int request = 0; request <= ATTEMPTS; request++) {
            expectError(turnOff(token, "wrong", wrongCode()), "400", ErrorCode.MFA_NOT_ENABLED);
        }
    }

    @Test
    void invalidRequestsAreRefusedAndNotCounted() throws Exception {
        String token = logIn(student);
        for (String password : List.of("", "\"current_password\": \"\",", "\"current_password\": \" \",")) {
            expectBadRequest(token, "disable", "{%s \"code\": \"%s\"}".formatted(password, currentCode()));
        }
        for (String code : List.of("", ", \"code\": \"12345\"", ", \"code\": \"1234567\"", ", \"code\": \"12345a\"")) {
            expectBadRequest(token, "disable", "{\"current_password\": \"%s\"%s}".formatted(PASSWORD, code));
        }
        expectDone(turnOff(token, PASSWORD, currentCode()));

        for (String body : List.of("{}", "{\"current_password\": \"\"}", "{\"current_password\": \" \"}")) {
            expectBadRequest(token, "setup", body);
        }
        startSetup(token);
        for (String body :
                List.of("{}", "{\"code\": \"12345\"}", "{\"code\": \"1234567\"}", "{\"code\": \"12345a\"}")) {
            expectBadRequest(token, "confirm", body);
        }
        expectDone(confirm(token, codeOf(student, 0)));
    }

    @Test
    void setupAndConfirmationShareOneLimit() throws Exception {
        turnMfaOff();
        String token = logIn(student);
        startSetup(token);

        expectError(confirm(token, wrongCode()), "400", ErrorCode.INVALID_CODE);
        expectError(confirm(token, wrongCode()), "400", ErrorCode.INVALID_CODE);
        for (int attempt = 2; attempt < ATTEMPTS; attempt++) {
            expectError(setUp(token, "wrong"), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }

        expectError(setUp(token, PASSWORD), "429", ErrorCode.TOO_MANY_REQUESTS);
        expectError(confirm(token, codeOf(student, 0)), "429", ErrorCode.TOO_MANY_REQUESTS);
        assertThat(isMfaOn(student)).isFalse();
    }

    @Test
    void theLimitForTurningOffDoesNotBlockTheLogin() throws Exception {
        String token = logIn(student);
        expectError(turnOff(token, "wrong", currentCode()), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
        for (int attempt = 1; attempt < ATTEMPTS; attempt++) {
            expectError(turnOff(token, PASSWORD, wrongCode()), "400", ErrorCode.INVALID_CODE);
        }

        expectError(turnOff(token, PASSWORD, currentCode()), "429", ErrorCode.TOO_MANY_REQUESTS);

        assertThat(isMfaOn(student)).isTrue();
        token(verify(newChallenge(student), currentCode()));
    }

    @Test
    void aSuccessResetsTheLimit() throws Exception {
        String token = logIn(student);
        for (int attempt = 1; attempt < ATTEMPTS; attempt++) {
            turnOff(token, "wrong", currentCode());
        }
        expectDone(turnOff(token, PASSWORD, currentCode()));

        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            expectError(setUp(token, "wrong"), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }
    }

    @Test
    void theOwnerGetsOneEmailAfterTheConfirmation() throws Exception {
        turnMfaOff();
        String email = student + "@example.com";
        jdbcTemplate.update("update student set email = ? where email = ?", email, student);
        String token = logIn(email);
        String secret = startSetup(token);
        String code = codeOf(email, 0);
        expectError(confirm(token, wrongCode()), "400", ErrorCode.INVALID_CODE);
        Mockito.verify(mailSender, never()).send(any(MimeMessage.class));

        expectDone(confirm(token, code));

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        Mockito.verify(mailSender, timeout(10_000)).send(sent.capture());
        assertThat(sent.getValue().getAllRecipients())
                .extracting(Object::toString)
                .containsExactly(email);
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        sent.getValue().writeTo(content);
        assertThat(content.toString(StandardCharsets.UTF_8))
                .contains("contact an admin")
                .doesNotContain(secret, "href");
    }

    @Test
    void mfaStaysOnWhenTheEmailCannotBeSent() throws Exception {
        turnMfaOff();
        doThrow(new MailSendException("mail server is down")).when(mailSender).send(any(MimeMessage.class));
        String token = logIn(student);
        startSetup(token);

        expectDone(confirm(token, codeOf(student, 0)));

        Mockito.verify(mailSender, timeout(10_000)).send(any(MimeMessage.class));
        assertThat(isMfaOn(student)).isTrue();
    }

    @Test
    void callersWithoutATokenAreRefused() throws Exception {
        expectError(mockMvc.perform(get("/api/v1/mfa/totp")), "401", ErrorCode.UNAUTHENTICATED);
        for (String action : List.of("setup", "confirm", "disable")) {
            expectError(mockMvc.perform(post("/api/v1/mfa/totp/" + action)), "401", ErrorCode.UNAUTHENTICATED);
        }
    }

    private String startSetup(String token) throws Exception {
        String response = setUp(token, PASSWORD)
                .andExpect(jsonPath("$.status").value("200"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(response, "$.data.secret");
    }

    private ResultActions setUp(String token, String password) throws Exception {
        return sendSettings(token, "setup", "{\"current_password\": \"%s\"}".formatted(password));
    }

    private void expectBadRequest(String token, String action, String body) throws Exception {
        expectError(sendSettings(token, action, body), "400", ErrorCode.BAD_REQUEST);
    }

    private static void expectDone(ResultActions result) throws Exception {
        result.andExpect(jsonPath("$.status").value("204"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    private void expectStatus(String token, boolean enabled) throws Exception {
        mockMvc.perform(get("/api/v1/mfa/totp").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data.enabled").value(enabled));
    }

    /** A code of the secret that the setup created. */
    private String codeOf(String email, long stepsAway) {
        return TotpCodes.codeAt(savedSecret(email), TotpCodes.stepAt(Instant.now()) + stepsAway);
    }

    private byte[] savedSecret(String email) {
        return transaction.execute(_ -> {
            var account = email.equals(staff) ? findStaff(email) : findStudent(email);
            return cipher.decrypt(account.getTotp().secretEncrypted(), account.ref());
        });
    }

    private void startedMinutesAgo(int minutes) {
        jdbcTemplate.update(
                "update student set totp_setup_started_at = now() - make_interval(mins => ?) where email = ?",
                minutes,
                student);
    }
}
