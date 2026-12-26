package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.LoginAttemptStore;
import com.backend.elearning.identity.internal.PasswordResetTokenStore;
import com.backend.elearning.identity.model.AccountLockout;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;

/** A new password or an admin unlocks the login of an account at once (spec 008). */
class LoginUnlockTest extends LoginSecurityTest {

    private static final String WRONG = "mistaken-secret";
    private static final String NEW_PASSWORD = "changed-secret";
    private static final int THRESHOLD = 5;

    @Autowired
    private PasswordResetTokenStore passwordResetTokenStore;

    @MockitoSpyBean
    private LoginAttemptStore loginAttemptStore;

    @BeforeEach
    void lockAfterFiveFailures() {
        saveLockout(new AccountLockout(true, THRESHOLD, 15, 15));
    }

    @Test
    void aPasswordResetUnlocks() throws Exception {
        lock(student);

        expectNoContent(reset(NEW_PASSWORD));

        expectLoggedIn(login(student, NEW_PASSWORD));
    }

    @Test
    void aRefusedResetKeepsTheLock() throws Exception {
        lock(student);

        expectError(reset("weak"), "400", ErrorCode.PASSWORD_POLICY_VIOLATED);

        expectLocked(student, PASSWORD);
    }

    @Test
    void anOwnPasswordChangeUnlocks() throws Exception {
        String studentToken = tokenOf(student);
        String staffToken = tokenOf(staff);
        lock(student);
        lock(staff);

        changeOwn(studentToken, "/api/v1/students/password")
                .andExpect(jsonPath("$.status").value("200"));
        expectNoContent(changeOwn(staffToken, "/api/v1/admin/users/password"));

        expectLoggedIn(login(student, NEW_PASSWORD));
        expectLoggedIn(login(staff, NEW_PASSWORD));
    }

    @Test
    void aPasswordFromAnAdminUnlocks() throws Exception {
        lock(staff);

        updateStaff(staff, NEW_PASSWORD).andExpect(jsonPath("$.status").value("200"));

        expectLoggedIn(login(staff, NEW_PASSWORD));
    }

    @Test
    void aPasswordAndEmailFromAnAdminUnlockTheNewEmail() throws Exception {
        String newEmail = "new-" + staff;
        lock(newEmail);

        updateStaff(newEmail, NEW_PASSWORD).andExpect(jsonPath("$.status").value("200"));

        expectLoggedIn(login(newEmail, NEW_PASSWORD));
    }

    @Test
    void anUpdateWithoutAPasswordKeepsTheLock() throws Exception {
        lock(staff);

        updateStaff(staff, "").andExpect(jsonPath("$.status").value("200"));

        expectLocked(staff, PASSWORD);
    }

    @Test
    void anAdminUnlocksStudentsAndStaff_alsoWhenTheyAreNotLocked() throws Exception {
        String token = tokenOf(admin);
        lock(student);
        lock(staff);
        lock(admin);

        for (int i = 0; i < 2; i++) {
            expectNoContent(unlock(token, "students", studentId(student)));
            expectNoContent(unlock(token, "users", staffId(staff)));
            expectNoContent(unlock(token, "users", staffId(admin)));
        }

        for (String email : List.of(student, staff, admin)) {
            expectLoggedIn(login(email, PASSWORD));
        }
    }

    @Test
    void unlockingAlsoRemovesTheCount() throws Exception {
        String token = tokenOf(admin);
        fail(student, THRESHOLD - 1);

        expectNoContent(unlock(token, "students", studentId(student)));

        fail(student, THRESHOLD - 1);
        expectLoggedIn(login(student, PASSWORD));
    }

    @Test
    void unknownAccountsAreNotFound() throws Exception {
        String token = tokenOf(admin);

        expectError(unlock(token, "students", UNKNOWN_ID), "400", ErrorCode.STUDENT_NOT_FOUND);
        expectError(unlock(token, "users", UNKNOWN_ID), "400", ErrorCode.USER_NOT_FOUND);
    }

    @Test
    void onlyAdminsCanUnlock() throws Exception {
        List<String> tokens = List.of(tokenOf(student), tokenOf(staff));
        lock(student);
        lock(staff);

        for (String path : List.of(path("students", studentId(student)), path("users", staffId(staff)))) {
            for (String token : tokens) {
                expectError(sendAs(token, delete(path), ""), "403", ErrorCode.UNAUTHORIZED);
            }
            expectError(mockMvc.perform(delete(path)), "401", ErrorCode.UNAUTHENTICATED);
        }

        expectLocked(student, PASSWORD);
        expectLocked(staff, PASSWORD);
    }

    /** Redis can fail right after the reset token was used. */
    @Test
    void aResetSucceeds_whenOnlyTheLockCannotBeRemoved() throws Exception {
        doThrow(new RedisConnectionFailureException("down"))
                .when(loginAttemptStore)
                .clear(anyString());

        expectNoContent(reset(NEW_PASSWORD));

        expectLoggedIn(login(student, NEW_PASSWORD));
    }

    private ResultActions reset(String password) throws Exception {
        return send(put("/api/v1/auth/password"), """
                {"email": "%s", "password": "%s"}""".formatted(passwordResetTokenStore.issue(student), password));
    }

    private ResultActions changeOwn(String token, String path) throws Exception {
        return sendAs(token, put(path), """
                {"current_password": "%s", "new_password": "%s"}""".formatted(PASSWORD, NEW_PASSWORD));
    }

    private ResultActions updateStaff(String email, String password) throws Exception {
        return sendAs(tokenOf(admin), put("/api/v1/admin/users/" + staffId(staff)), """
                {"email": "%s", "first_name": "New", "last_name": "Name", "password": "%s", "gender": "FEMALE",
                 "active": true, "day": 1, "month": 1, "year": 1990, "role": "ROLE_INSTRUCTOR"}""".formatted(email, password));
    }

    private ResultActions unlock(String token, String accounts, Long id) throws Exception {
        return sendAs(token, delete(path(accounts, id)), "");
    }

    private static String path(String accounts, Long id) {
        return "/api/v1/admin/%s/%d/login-lock".formatted(accounts, id);
    }

    private void fail(String email, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            expectError(login(email, WRONG), "400", ErrorCode.AUTH_ERROR);
        }
    }

    private void lock(String email) throws Exception {
        fail(email, THRESHOLD - 1);
        expectLocked(email, WRONG);
    }

    private void expectLocked(String email, String password) throws Exception {
        expectError(login(email, password), "429", ErrorCode.ACCOUNT_LOCKED);
    }

    private static void expectNoContent(ResultActions result) throws Exception {
        result.andExpect(jsonPath("$.status").value("204"));
        assertThat(content(result)).doesNotContain(PASSWORD, NEW_PASSWORD);
    }
}
