package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Admins see who has MFA on, and remove it for someone who lost their phone (spec 007). */
class MfaAdminTest extends MfaApiTest {

    private static final String ALL_COLUMNS =
            "totp_secret_encrypted, totp_setup_started_at, totp_confirmed_at, totp_last_used_step";
    private static final long UNKNOWN_ID = Long.MAX_VALUE;

    private String admin;

    @BeforeEach
    void logInAdmin() throws Exception {
        admin = logInAsAdmin();
    }

    @Test
    void afterARemovalTheAccountLogsInWithoutACode() throws Exception {
        for (String email : List.of(student, staff)) {
            String token = logIn(email);

            removeMfa(admin, email).andExpect(jsonPath("$.status").value("204"));

            expectError(listSessions(token), "401", ErrorCode.INVALID_TOKEN);
            assertThat(totpColumns(email, ALL_COLUMNS)).isZero();
            sendLogin(email).andExpect(jsonPath("$.data.token").isNotEmpty());
        }
        listSessions(admin).andExpect(jsonPath("$.status").value("200"));
    }

    @Test
    void aPasswordChangeByAnAdminKeepsMfaOn() throws Exception {
        Long id = findStaff(staff).getId();
        String email = staff + "@example.com";
        mockMvc.perform(put("/api/v1/admin/users/" + id)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "first_name": "New", "last_name": "Name", "password": "secret-2",
                                 "gender": "FEMALE", "active": true, "day": 1, "month": 1, "year": 1990,
                                 "role": "ROLE_INSTRUCTOR"}""".formatted(email)))
                .andExpect(jsonPath("$.status").value("200"));

        ResultActions login = sendLogin(email, "secret-2")
                .andExpect(jsonPath("$.data.mfa_required").value(true))
                .andExpect(jsonPath("$.data.token").value(nullValue()));

        token(verify(challengeId(login), currentCode()));
    }

    @Test
    void unknownAccountsAreNotFound() throws Exception {
        expectError(removeMfa(admin, "students", UNKNOWN_ID), "400", ErrorCode.STUDENT_NOT_FOUND);
        expectError(removeMfa(admin, "users", UNKNOWN_ID), "400", ErrorCode.USER_NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void onlyMfaThatIsOnCanBeRemoved(boolean setupStarted) throws Exception {
        if (setupStarted) {
            waitForConfirmation();
        } else {
            turnMfaOff();
        }
        for (String email : List.of(student, staff)) {
            String token = logIn(email);

            expectError(removeMfa(admin, email), "400", ErrorCode.MFA_NOT_ENABLED);

            listSessions(token).andExpect(jsonPath("$.status").value("200"));
            assertThat(totpColumns(email, "totp_secret_encrypted")).isEqualTo(setupStarted ? 1 : 0);
        }
    }

    @Test
    void adminsCannotRemoveTheirOwnMfa() throws Exception {
        jdbcTemplate.update("update \"user\" set role = 'ROLE_ADMIN' where email = ?", staff);
        String token = logIn(staff);

        expectError(removeMfa(token, staff), "400", ErrorCode.BAD_REQUEST);

        assertThat(isMfaOn(staff)).isTrue();
        listSessions(token).andExpect(jsonPath("$.status").value("200"));
    }

    @Test
    void aStudentWithTheIdOfTheAdminIsAnotherAccount() throws Exception {
        long sameId = ThreadLocalRandom.current().nextLong(1_000_000_000, UNKNOWN_ID);
        jdbcTemplate.update("update student set id = ? where email = ?", sameId, student);
        jdbcTemplate.update("update \"user\" set id = ?, role = 'ROLE_ADMIN' where email = ?", sameId, staff);
        turnMfaOn();

        removeMfa(logIn(staff), student).andExpect(jsonPath("$.status").value("204"));

        assertThat(isMfaOn(student)).isFalse();
        assertThat(isMfaOn(staff)).isTrue();
    }

    @Test
    void onlyAdminsCanRemoveMfa() throws Exception {
        for (String target : List.of(student, staff)) {
            expectError(removeMfa(logIn(student), target), "403", ErrorCode.UNAUTHORIZED);
            expectError(removeMfa(logIn(staff), target), "403", ErrorCode.UNAUTHORIZED);
            expectError(mockMvc.perform(delete(mfaPath(target))), "401", ErrorCode.UNAUTHENTICATED);
            assertThat(isMfaOn(target)).isTrue();
        }
    }

    @Test
    void bothListsShowWhoHasMfaOn() throws Exception {
        expectListed(true);
        waitForConfirmation();
        expectListed(false);
        turnMfaOff();
        expectListed(false);
    }

    @Test
    void otherAccountDataDoesNotShowMfa() throws Exception {
        getAsAdmin("/api/v1/admin/users/" + findStaff(staff).getId())
                .andExpect(jsonPath("$.data.email").value(staff))
                .andExpect(jsonPath("$.data.mfa_enabled").doesNotExist());
        verify(newChallenge(staff), currentCode())
                .andExpect(jsonPath("$.data.user.email").value(staff))
                .andExpect(jsonPath("$.data.user.mfa_enabled").doesNotExist());
    }

    private void expectListed(boolean mfaEnabled) throws Exception {
        getAsAdmin("/api/v1/admin/students/paging?keyword=" + student)
                .andExpect(jsonPath("$.data.content[0].email").value(student))
                .andExpect(jsonPath("$.data.content[0].mfa_enabled").value(mfaEnabled));
        getAsAdmin("/api/v1/admin/users/paging?keyword=" + staff)
                .andExpect(jsonPath("$.data.content[0].email").value(staff))
                .andExpect(jsonPath("$.data.content[0].photo_url").hasJsonPath())
                .andExpect(jsonPath("$.data.content[0].role").value("ROLE_INSTRUCTOR"))
                .andExpect(jsonPath("$.data.content[0].mfa_enabled").value(mfaEnabled));
    }

    private ResultActions getAsAdmin(String path) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + admin));
    }
}
