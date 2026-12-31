package com.backend.elearning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.User;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

/** Checks who gets a token at login, and what the others are told. */
class LoginTest extends CourseApiTest {

    private static final String PASSWORD = "secret-1";

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void activeAccountsGetAToken() throws Exception {
        saveStudent(true, true);
        saveOwner(true);

        login(otherStudent, PASSWORD).andExpect(jsonPath("$.data.token").isNotEmpty());
        login(owner, PASSWORD).andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @ParameterizedTest
    @CsvSource({"false, ACCOUNT_NOT_VERIFIED", "true, ACCOUNT_DISABLED"})
    void inactiveStudentIsToldWhy_onlyWithTheRightPassword(boolean emailVerified, ErrorCode expected) throws Exception {
        saveStudent(false, emailVerified);

        expectError(login(otherStudent, PASSWORD), "400", expected);
        expectError(login(otherStudent, "wrong"), "400", ErrorCode.AUTH_ERROR);
    }

    @Test
    void deactivatedStaffIsToldWhy_onlyWithTheRightPassword() throws Exception {
        saveOwner(false);

        expectError(login(owner, PASSWORD), "400", ErrorCode.ACCOUNT_DISABLED);
        expectError(login(owner, "wrong"), "400", ErrorCode.AUTH_ERROR);
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .header(SignInSites.HEADER, siteOf(email))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}""".formatted(email, password)));
    }

    private void saveStudent(boolean active, boolean emailVerified) {
        transaction.executeWithoutResult(_ -> {
            var student = findStudent(otherStudent);
            student.setPassword(passwordEncoder.encode(PASSWORD));
            student.setActive(active);
            student.setEmailVerified(emailVerified);
        });
    }

    private void saveOwner(boolean active) {
        transaction.executeWithoutResult(_ -> {
            User user = entityManager
                    .createQuery("select u from User u where u.email = :email", User.class)
                    .setParameter("email", owner)
                    .getSingleResult();
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setActive(active);
            user.setGender(EGender.FEMALE);
            user.setDateOfBirth(LocalDate.EPOCH);
        });
    }
}
