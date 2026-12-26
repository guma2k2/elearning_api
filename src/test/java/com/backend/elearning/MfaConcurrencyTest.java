package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.EmailChangeStore;
import com.backend.elearning.identity.model.PendingEmailChange;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Overlapping requests never open more sessions than codes and challenges allow (spec 007). */
class MfaConcurrencyTest extends MfaApiTest {

    private static final String TURN_ON = "totp_confirmed_at = now()";
    private static final String TURN_OFF = "totp_secret_encrypted = null, totp_setup_started_at = null, "
            + "totp_confirmed_at = null, totp_last_used_step = null";

    @Autowired
    private EmailChangeStore emailChangeStore;

    @Test
    void theSameChallengeAndCodeOpenOneSession() throws Exception {
        String challengeId = newChallenge(student);
        String code = currentCode();

        List<Future<ResultActions>> responses =
                sendInOrder(() -> verify(challengeId, code), () -> verify(challengeId, code));

        token(responses.getFirst().get());
        expectError(responses.getLast().get(), "400", ErrorCode.INVALID_CODE);
        assertThat(sessionsOf(student)).isEqualTo(1);
    }

    /** Both codes are valid, so only the deleted challenge can stop the second request. */
    @Test
    void theSameChallengeWithTwoValidCodesOpensOneSession() throws Exception {
        String challengeId = newChallenge(student);
        String older = codeStepsAway(0);
        String newer = codeStepsAway(1);

        List<Future<ResultActions>> responses =
                sendInOrder(() -> verify(challengeId, older), () -> verify(challengeId, newer));

        token(responses.getFirst().get());
        expectError(responses.getLast().get(), "400", ErrorCode.MFA_CHALLENGE_EXPIRED);
        assertThat(sessionsOf(student)).isEqualTo(1);

        // The refused request did not use up its code.
        token(verify(newChallenge(student), newer));
    }

    @Test
    void theSameCodeWithTwoChallengesOpensOneSession() throws Exception {
        String first = newChallenge(student);
        String second = newChallenge(student);
        String code = currentCode();

        List<Future<ResultActions>> responses = sendInOrder(() -> verify(first, code), () -> verify(second, code));

        token(responses.getFirst().get());
        expectError(responses.getLast().get(), "400", ErrorCode.INVALID_CODE);
        assertThat(sessionsOf(student)).isEqualTo(1);
    }

    /** MFA was still off when the login checked it, so only the check after the lock can stop the login. */
    @Test
    void loginsFail_whenMfaIsTurnedOnWhileTheyAreRunning() throws Exception {
        for (Callable<ResultActions> login :
                List.<Callable<ResultActions>>of(() -> sendLogin(student), () -> sendSocialLogin("github"))) {
            jdbcTemplate.update("update student set totp_confirmed_at = null where email = ?", student);

            List<Future<ResultActions>> response = sendWhileLocked(
                    "update student set totp_confirmed_at = now() where email = ? returning id", student, login);

            expectError(response.getFirst().get(), "400", ErrorCode.AUTH_ERROR);
        }
        assertThat(sessionsOf(student)).isZero();
    }

    @Test
    void staffLoginFails_whenMfaIsTurnedOnWhileItIsRunning() throws Exception {
        jdbcTemplate.update("update \"user\" set totp_confirmed_at = null where email = ?", staff);

        List<Future<ResultActions>> response = sendWhileLocked(
                "update \"user\" set totp_confirmed_at = now() where email = ? returning id",
                staff,
                () -> sendLogin(staff));

        expectError(response.getFirst().get(), "400", ErrorCode.AUTH_ERROR);
        assertThat(sessionsOf(staff)).isZero();
    }

    @Test
    void aLoginThatWaitsForTheConfirmationFails() throws Exception {
        waitForConfirmation();
        String token = logIn(student);
        String code = currentCode();

        List<Future<ResultActions>> responses = sendInOrder(() -> confirm(token, code), () -> sendLogin(student));

        responses.getFirst().get().andExpect(jsonPath("$.status").value("204"));
        expectError(responses.getLast().get(), "400", ErrorCode.AUTH_ERROR);
        listSessions(token).andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void theConfirmationEndsTheSessionOfALoginItWaitedFor() throws Exception {
        waitForConfirmation();
        String token = logIn(student);
        String code = currentCode();

        List<Future<ResultActions>> responses = sendInOrder(() -> sendLogin(student), () -> confirm(token, code));

        String loggedIn = token(responses.getFirst().get());
        responses.getLast().get().andExpect(jsonPath("$.status").value("204"));
        expectError(listSessions(loggedIn), "401", ErrorCode.INVALID_TOKEN);
        listSessions(token).andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void theSameCodeTurnsMfaOnOrOffOnlyOnce() throws Exception {
        waitForConfirmation();
        String token = logIn(student);
        String code = currentCode();
        List<Future<ResultActions>> confirmations = sendInOrder(() -> confirm(token, code), () -> confirm(token, code));
        confirmations.getFirst().get().andExpect(jsonPath("$.status").value("204"));
        expectError(confirmations.getLast().get(), "400", ErrorCode.MFA_ALREADY_ENABLED);

        forgetUsedCodes();
        String offCode = currentCode();
        List<Future<ResultActions>> removals =
                sendInOrder(() -> turnOff(token, PASSWORD, offCode), () -> turnOff(token, PASSWORD, offCode));
        removals.getFirst().get().andExpect(jsonPath("$.status").value("204"));
        expectError(removals.getLast().get(), "400", ErrorCode.MFA_NOT_ENABLED);
    }

    @Test
    void aCodeUsedByALoginCannotTurnMfaOffAtTheSameTime() throws Exception {
        String token = logIn(student);
        String challengeId = newChallenge(student);
        String code = currentCode();

        List<Future<ResultActions>> responses =
                sendInOrder(() -> verify(challengeId, code), () -> turnOff(token, PASSWORD, code));

        token(responses.getFirst().get());
        expectError(responses.getLast().get(), "400", ErrorCode.INVALID_CODE);
        assertThat(isMfaOn(student)).isTrue();
    }

    @Test
    void aRemovalEndsTheSessionOfALoginItWaitedFor() throws Exception {
        String admin = logInAsAdmin();
        String challengeId = newChallenge(student);
        String code = currentCode();

        List<Future<ResultActions>> responses =
                sendInOrder(() -> verify(challengeId, code), () -> removeMfa(admin, student));

        String loggedIn = token(responses.getFirst().get());
        responses.getLast().get().andExpect(jsonPath("$.status").value("204"));
        expectError(listSessions(loggedIn), "401", ErrorCode.INVALID_TOKEN);
        assertThat(isMfaOn(student)).isFalse();
    }

    @Test
    void aLoginThatWaitsForTheRemovalStartsAgain() throws Exception {
        String admin = logInAsAdmin();
        String challengeId = newChallenge(student);
        String code = currentCode();

        List<Future<ResultActions>> responses =
                sendInOrder(() -> removeMfa(admin, student), () -> verify(challengeId, code));

        responses.getFirst().get().andExpect(jsonPath("$.status").value("204"));
        expectError(responses.getLast().get(), "400", ErrorCode.MFA_CHALLENGE_EXPIRED);
        assertThat(sessionsOf(student)).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void changesOfAStudentDoNotUndoAnMfaChange(boolean turnedOn) throws Exception {
        Long id = findStudent(student).getId();
        emailChangeStore.save(id, new PendingEmailChange("111111", "222222", "changed-" + student));

        expectMfaChangeIsKept(
                turnedOn, "student", id, token -> sendPut(token, "/api/v1/students/profile", """
                {"id": %s, "first_name": "New", "last_name": "Name"}""".formatted(id)));
        expectMfaChangeIsKept(
                turnedOn, "student", id, token -> sendPut(token, "/api/v1/students/password", """
                {"current_password": "%1$s", "new_password": "%1$s"}""".formatted(PASSWORD)));
        expectMfaChangeIsKept(turnedOn, "student", id, token -> sendPut(token, "/api/v1/students/email", """
                {"current_email_code": "111111", "new_email_code": "222222"}"""));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void changesOfAStaffUserDoNotUndoAnMfaChange(boolean turnedOn) throws Exception {
        Long id = findStaff(staff).getId();

        expectMfaChangeIsKept(turnedOn, "\"user\"", id, token -> sendPut(token, "/api/v1/admin/users/" + id, """
                {"first_name": "New", "last_name": "Name", "gender": "FEMALE", "active": true,
                 "day": 1, "month": 1, "year": 1990, "role": "ROLE_INSTRUCTOR"}"""));
        expectMfaChangeIsKept(
                turnedOn,
                "\"user\"",
                id,
                token -> sendPut(token, "/api/v1/admin/users/password", """
                {"current_password": "%1$s", "new_password": "%1$s"}""".formatted(PASSWORD)));
        expectMfaChangeIsKept(
                turnedOn,
                "\"user\"",
                id,
                token -> sendPut(token, "/api/v1/admin/users/email", """
                {"current_password": "%s", "new_email": "new-%s@example.com"}""".formatted(PASSWORD, id)));
    }

    @Test
    void mfaChangesDoNotUndoAProfileUpdate() throws Exception {
        waitForConfirmation();
        String token = logIn(student);
        String renamed = "update student set first_name = ? || first_name where email = '" + student + "' returning id";
        jdbcTemplate.update("update student set first_name = '' where email = ?", student);

        String code = currentCode();
        sendWhileLocked(renamed, "A", () -> confirm(token, code))
                .getFirst()
                .get()
                .andExpect(jsonPath("$.status").value("204"));
        forgetUsedCodes();
        String offCode = currentCode();
        sendWhileLocked(renamed, "B", () -> turnOff(token, PASSWORD, offCode))
                .getFirst()
                .get()
                .andExpect(jsonPath("$.status").value("204"));

        assertThat(findStudent(student).getFirstName()).isEqualTo("BA");
        assertThat(isMfaOn(student)).isFalse();
    }

    /** Sends the change while MFA is being turned on or off, but is not saved yet. */
    private void expectMfaChangeIsKept(boolean turnedOn, String table, Long id, AccountChange change) throws Exception {
        String email = jdbcTemplate.queryForObject("select email from " + table + " where id = ?", String.class, id);
        turnMfaOn();
        if (turnedOn) {
            waitForConfirmation();
        }
        String token = logIn(email);

        sendWhileLocked(
                        "update " + table + " set " + (turnedOn ? TURN_ON : TURN_OFF) + " where email = ? returning id",
                        email,
                        () -> change.send(token))
                .getFirst()
                .get()
                .andExpect(jsonPath("$.status").value(startsWith("20")));

        assertThat(jdbcTemplate.queryForMap(
                        "select totp_confirmed_at is not null as mfa, totp_secret_encrypted is not null as secret from "
                                + table + " where id = ?",
                        id))
                .containsEntry("mfa", turnedOn)
                .containsEntry("secret", turnedOn);
    }

    private ResultActions sendPut(String token, String path, String body) throws Exception {
        return mockMvc.perform(put(path)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @SafeVarargs
    private List<Future<ResultActions>> sendInOrder(Callable<ResultActions>... requests) {
        return sendWhileLocked("select id from student where email = ? for update", student, requests);
    }

    /** Sends the requests while the account is locked. They wait in this order, and continue after the commit. */
    @SafeVarargs
    private List<Future<ResultActions>> sendWhileLocked(
            String statement, String email, Callable<ResultActions>... requests) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return transaction.execute(_ -> {
                assertThat(jdbcTemplate.queryForList(statement, email)).hasSize(1);
                List<Future<ResultActions>> responses = new ArrayList<>();
                for (Callable<ResultActions> request : requests) {
                    responses.add(executor.submit(request));
                    await().atMost(Duration.ofSeconds(10)).until(() -> waitingQueries() == responses.size());
                }
                return responses;
            });
        }
    }

    private int waitingQueries() {
        return jdbcTemplate.queryForObject(
                "select count(*) from pg_stat_activity where wait_event_type = 'Lock'", Integer.class);
    }

    @FunctionalInterface
    private interface AccountChange {

        ResultActions send(String token) throws Exception;
    }
}
