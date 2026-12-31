package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.PasswordResetTokenStore;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.PasswordPolicy;
import com.backend.elearning.identity.service.StudentCredentialService;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Every place that sets a password applies the same requirements (spec 008). */
@ExtendWith(OutputCaptureExtension.class)
class PasswordPolicyTest extends LoginSecurityTest {

    private static final PasswordPolicy TURNED_OFF = new PasswordPolicy(false, 20, 40, true, true, true, true);
    // 25 characters, but 75 bytes.
    private static final String TOO_MANY_BYTES = "ế".repeat(25);

    @Autowired
    private PasswordResetTokenStore passwordResetTokenStore;

    @Autowired
    private StudentCredentialService studentCredentialService;

    enum Place {
        REGISTRATION,
        RESET,
        STUDENT_CHANGE,
        STAFF_CHANGE,
        ADMIN_CREATES_STAFF,
        ADMIN_CHANGES_STAFF
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void defaultsNeedEightCharacters(Place place) throws Exception {
        List<Map<String, Object>> before = accounts();

        expectRefused(set(place, "seven-7"), "Password must have at least 8 characters");

        assertThat(accounts()).isEqualTo(before);
        expectAccepted(set(place, "eight--8"));
        assertThat(accounts()).isNotEqualTo(before);
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void everyTypeOfCharacterCanBeRequired(Place place) throws Exception {
        List<Map<String, Object>> before = accounts();

        savePolicy(new PasswordPolicy(true, 8, 64, true, false, false, false));
        expectRefused(set(place, "lower-1đ"), "Password must contain an uppercase letter");
        savePolicy(new PasswordPolicy(true, 8, 64, false, true, false, false));
        expectRefused(set(place, "UPPER-1Đ"), "Password must contain a lowercase letter");
        savePolicy(new PasswordPolicy(true, 8, 64, false, false, true, false));
        expectRefused(set(place, "Without-"), "Password must contain a number");
        savePolicy(new PasswordPolicy(true, 8, 64, false, false, false, true));
        expectRefused(set(place, "Without 1"), "Password must contain a special character");

        assertThat(accounts()).isEqualTo(before);
        savePolicy(new PasswordPolicy(true, 8, 64, true, true, true, true));
        expectAccepted(set(place, "Đủ loại-1"));
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void oneMessageListsEverythingThatIsMissing(Place place) throws Exception {
        savePolicy(new PasswordPolicy(true, 10, 64, true, false, true, false));

        expectRefused(
                set(place, "matkhau"),
                "Password must have at least 10 characters, contain an uppercase letter and contain a number");
    }

    @Test
    void theMessageIsInTheLanguageOfTheRequest() throws Exception {
        savePolicy(new PasswordPolicy(true, 8, 64, false, false, true, false));

        ResultActions result = mockMvc.perform(post("/api/v1/auth/register")
                .header(SignInSites.HEADER, STUDENT_SITE)
                .header(HttpHeaders.ACCEPT_LANGUAGE, "vi-VN,vi;q=0.9,en;q=0.8")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "a@example.com", "first_name": "New", "last_name": "Name", "password": "matkhau"}"""));

        expectRefused(result, "Mật khẩu phải có ít nhất 8 ký tự và chứa một chữ số");
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void aMinimumStaysWhenThePolicyIsOff(Place place) throws Exception {
        savePolicy(TURNED_OFF);
        List<Map<String, Object>> before = accounts();

        expectRefused(set(place, "seven-7"), "Password must have at least 8 characters");
        expectRefused(set(place, TOO_MANY_BYTES), "Password must take at most 72 bytes");

        assertThat(accounts()).isEqualTo(before);
        expectAccepted(set(place, "a".repeat(72)));
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void moreThan72BytesAreRefused(Place place) throws Exception {
        expectRefused(set(place, TOO_MANY_BYTES), "Password must take at most 72 bytes");
    }

    @ParameterizedTest
    @EnumSource(value = Place.class, mode = EnumSource.Mode.EXCLUDE, names = "ADMIN_CHANGES_STAFF")
    void anEmptyPasswordIsABadRequest(Place place) throws Exception {
        List<Map<String, Object>> before = accounts();

        for (String password : new String[] {null, "", "         "}) {
            expectError(set(place, password), "400", ErrorCode.BAD_REQUEST);
        }

        assertThat(accounts()).isEqualTo(before);
    }

    @Test
    void anEmptyPasswordInAStaffUpdateKeepsTheOldOne() throws Exception {
        for (String password : new String[] {null, "", "         "}) {
            String firstName = UUID.randomUUID().toString().substring(0, 8);

            expectAccepted(updateStaff(tokenOf(admin), staff, firstName, password));

            assertThat(jdbcTemplate.queryForObject(
                            "select first_name from \"user\" where email = ?", String.class, staff))
                    .isEqualTo(firstName);
            expectLoggedIn(login(staff, PASSWORD));
        }
    }

    @Test
    void theOwnPasswordCannotBeSetByTheStaffUpdate() throws Exception {
        for (String password : List.of("weak", "strong-enough-1")) {
            expectError(updateStaff(tokenOf(admin), admin, "New", password), "400", ErrorCode.BAD_REQUEST);
        }
    }

    @Test
    void anInstructorLearnsNothingFromUpdatingAnotherUser() throws Exception {
        expectError(updateStaff(tokenOf(staff), admin, "New", "weak"), "403", ErrorCode.UNAUTHORIZED);
    }

    @Test
    void weakPasswordsUseUpNoCodeRequest() throws Exception {
        String email = newEmail();
        for (int i = 0; i < 4; i++) {
            expectRefused(register(email, "weak"), "Password must have at least 8 characters");
        }

        expectAccepted(register(email, "strong-enough-1"));
    }

    @Test
    void aWeakPasswordDoesNotUseUpTheResetToken() throws Exception {
        String token = passwordResetTokenStore.issue(student);

        expectRefused(reset(token, "weak"), "Password must have at least 8 characters");

        expectAccepted(reset(token, "strong-enough-1"));
        expectLoggedIn(login(student, "strong-enough-1"));
    }

    @Test
    void weakPasswordsUseUpNoAttemptAtTheCurrentPassword() throws Exception {
        for (Place place : List.of(Place.STUDENT_CHANGE, Place.STAFF_CHANGE)) {
            for (int i = 0; i < 11; i++) {
                expectRefused(set(place, "weak"), "Password must have at least 8 characters");
            }

            expectAccepted(set(place, "strong-enough-1"));
        }
    }

    @Test
    void anOldShortPasswordKeepsWorking() throws Exception {
        String old = "old-12";
        jdbcTemplate.update("update student set password = ? where email = ?", passwordEncoder.encode(old), student);

        String token = JsonPath.read(content(expectLoggedIn(login(student, old))), "$.data.token");

        expectAccepted(sendAs(token, put("/api/v1/students/password"), """
                {"current_password": "%s", "new_password": "strong-enough-1"}""".formatted(old)));
    }

    @Test
    void aGeneratedPasswordFollowsThePolicyAndLogsIn() throws Exception {
        savePolicy(new PasswordPolicy(true, 20, 64, true, true, true, true));

        String password =
                studentCredentialService.generatePassword(studentId(student)).value();

        assertThat(password).hasSize(20);
        expectAccepted(set(Place.ADMIN_CREATES_STAFF, password));
        expectLoggedIn(login(student, password));
    }

    @Test
    void everyoneCanSeeTheRequirementsInEffect() throws Exception {
        assertThat(requirements())
                .isEqualTo(Map.of(
                        "min_length", 8,
                        "max_length", 64,
                        "require_uppercase", false,
                        "require_lowercase", false,
                        "require_number", false,
                        "require_special", false));

        savePolicy(new PasswordPolicy(true, 10, 40, true, false, true, false));
        assertThat(requirements())
                .isEqualTo(Map.of(
                        "min_length", 10,
                        "max_length", 40,
                        "require_uppercase", true,
                        "require_lowercase", false,
                        "require_number", true,
                        "require_special", false));

        savePolicy(TURNED_OFF);
        assertThat(requirements())
                .isEqualTo(Map.of(
                        "min_length", 8,
                        "max_length", 72,
                        "require_uppercase", false,
                        "require_lowercase", false,
                        "require_number", false,
                        "require_special", false));
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void noPasswordIsReturnedOrLogged(Place place, CapturedOutput output) throws Exception {
        String responses = content(set(place, "weak-pw")) + content(set(place, "strong-enough-1"));

        assertThat(responses).doesNotContain("weak-pw", "strong-enough-1", PASSWORD);
        assertThat(output.getAll()).doesNotContain("weak-pw", "strong-enough-1", PASSWORD);
    }

    private ResultActions set(Place place, String password) throws Exception {
        return switch (place) {
            case REGISTRATION -> register(newEmail(), password);
            case RESET -> reset(passwordResetTokenStore.issue(student), password);
            case STUDENT_CHANGE -> changeOwn(student, "/api/v1/students/password", password);
            case STAFF_CHANGE -> changeOwn(staff, "/api/v1/admin/users/password", password);
            case ADMIN_CREATES_STAFF ->
                sendAs(tokenOf(admin), post("/api/v1/admin/users"), staffBody(newEmail(), "New", password));
            case ADMIN_CHANGES_STAFF -> updateStaff(tokenOf(admin), staff, "New", password);
        };
    }

    private ResultActions register(String email, String password) throws Exception {
        return send(post("/api/v1/auth/register").header(SignInSites.HEADER, STUDENT_SITE), """
                {"email": "%s", "first_name": "New", "last_name": "Name", "password": %s}""".formatted(
                        email, json(password)));
    }

    private ResultActions reset(String token, String password) throws Exception {
        return send(put("/api/v1/auth/password"), """
                {"email": "%s", "password": %s}""".formatted(token, json(password)));
    }

    private ResultActions changeOwn(String email, String path, String password) throws Exception {
        return sendAs(tokenOf(email), put(path), """
                {"current_password": "%s", "new_password": %s}""".formatted(PASSWORD, json(password)));
    }

    private ResultActions updateStaff(String token, String email, String firstName, String password) throws Exception {
        return sendAs(token, put("/api/v1/admin/users/" + staffId(email)), staffBody(email, firstName, password));
    }

    private static String staffBody(String email, String firstName, String password) {
        return """
                {"email": "%s", "first_name": "%s", "last_name": "Name", "password": %s, "gender": "FEMALE",
                 "active": true, "photo": "photo.png", "day": 1, "month": 1, "year": 1990,
                 "role": "%s"}""".formatted(
                        email, firstName, json(password), email.startsWith("owner") ? "ROLE_ADMIN" : "ROLE_INSTRUCTOR");
    }

    private static String json(String password) {
        return password == null ? "null" : "\"" + password + "\"";
    }

    private static String newEmail() {
        return "new-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    private Map<String, Object> requirements() throws Exception {
        return JsonPath.read(content(mockMvc.perform(get("/api/v1/auth/password-policy"))), "$.data");
    }

    private void expectRefused(ResultActions result, String message) throws Exception {
        expectError(result, "400", ErrorCode.PASSWORD_POLICY_VIOLATED);
        result.andExpect(jsonPath("$.message").value(message));
    }

    private static void expectAccepted(ResultActions result) throws Exception {
        assertThat((String) JsonPath.read(content(result), "$.status")).isIn("200", "204");
    }

    private List<Map<String, Object>> accounts() {
        return jdbcTemplate.queryForList("""
                select 'student' as type, id, email, password, first_name from student
                union all
                select 'user', id, email, password, first_name from "user"
                order by type, id""");
    }
}
