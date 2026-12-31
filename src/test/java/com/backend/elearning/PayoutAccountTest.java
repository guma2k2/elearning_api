package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

/** Instructors save the bank account that they are paid to (spec 013, part C). */
@Import(RedisTestConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class PayoutAccountTest extends PayoutApiTest {

    private static final String PASSWORD = "current-secret";
    private static final String WRONG_PASSWORD = "mistaken-secret";
    private static final String NUMBER = "0123499999";
    private static final int ATTEMPT_LIMIT = 10;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private StringRedisTemplate redisTemplate;

    private String token;

    @BeforeEach
    void logInInstructors() throws Exception {
        redisTemplate.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
        token = logIn(owner);
    }

    @Test
    void withoutAnAccountTheDataIsNull() throws Exception {
        String response = body(viewAccount(token));

        assertThat(JsonPath.<String>read(response, "$.status")).isEqualTo("200");
        assertThat(JsonPath.<Object>read(response, "$.data")).isNull();
    }

    @Test
    void anAccountIsSavedAndChanged() throws Exception {
        Map<String, Object> saved =
                Map.of("bank_name", "TPBank", "account_number", NUMBER, "account_name", "NGUYEN VAN A");
        assertThat(PayoutApiTest.<Map<String, Object>>data(save(token, NUMBER, PASSWORD)))
                .isEqualTo(saved);
        assertThat(PayoutApiTest.<Map<String, Object>>data(viewAccount(token))).isEqualTo(saved);

        save(token, "VN12ab", PASSWORD).andExpect(jsonPath("$.status").value("200"));

        viewAccount(token).andExpect(jsonPath("$.data.account_number").value("VN12ab"));
        assertThat(count("payout_account")).isEqualTo(1);
    }

    @Test
    void aWrongPasswordChangesNothing() throws Exception {
        expectError(save(token, NUMBER, WRONG_PASSWORD), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
        assertThat(count("payout_account")).isZero();

        save(token, NUMBER, PASSWORD).andExpect(jsonPath("$.status").value("200"));
        expectError(save(token, "999999", WRONG_PASSWORD), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);

        viewAccount(token).andExpect(jsonPath("$.data.account_number").value(NUMBER));
    }

    @Test
    void theAttemptLimitIsSharedWithThePasswordChange() throws Exception {
        String otherToken = logIn(otherInstructor);
        for (int i = 0; i < ATTEMPT_LIMIT; i++) {
            ResultActions attempt =
                    i % 2 == 0 ? save(token, NUMBER, WRONG_PASSWORD) : changePassword(token, WRONG_PASSWORD);
            expectError(attempt, "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }

        expectError(save(token, NUMBER, PASSWORD), "429", ErrorCode.TOO_MANY_REQUESTS);
        expectError(changePassword(token, PASSWORD), "429", ErrorCode.TOO_MANY_REQUESTS);

        assertThat(count("payout_account")).isZero();
        save(otherToken, NUMBER, PASSWORD).andExpect(jsonPath("$.status").value("200"));
    }

    @Test
    void aSavedAccountResetsTheAttempts() throws Exception {
        for (int i = 0; i < ATTEMPT_LIMIT - 1; i++) {
            save(token, NUMBER, WRONG_PASSWORD);
        }

        save(token, NUMBER, PASSWORD).andExpect(jsonPath("$.status").value("200"));

        expectError(save(token, NUMBER, WRONG_PASSWORD), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
        save(token, NUMBER, PASSWORD).andExpect(jsonPath("$.status").value("200"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"bank_name", "account_number", "account_name", "current_password"})
    void everyFieldIsRequired(String field) throws Exception {
        String valid = json("TPBank", NUMBER, "NGUYEN VAN A", PASSWORD);
        for (String value : List.of("null", "\"\"", "\"   \"")) {
            String request = valid.replaceFirst("\"" + field + "\": \"[^\"]*\"", "\"" + field + "\": " + value);
            assertThat(request).isNotEqualTo(valid);
            expectError(putAccount(token, request), "400", ErrorCode.BAD_REQUEST);
        }
        String missing = valid.replaceFirst("\"" + field + "\"", "\"other\"");
        expectError(putAccount(token, missing), "400", ErrorCode.BAD_REQUEST);

        assertThat(count("payout_account")).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "1234567890123456789012345678901", "0123 499", "0123-4999", "tài-khoản", "àbcdef"})
    void aMalformedAccountNumberIsRefused(String number) throws Exception {
        expectError(save(token, number, PASSWORD), "400", ErrorCode.BAD_REQUEST);

        assertThat(count("payout_account")).isZero();
    }

    @ParameterizedTest
    @CsvSource({"100, 6, 200", "100, 30, 200", "101, 6, 400"})
    void theLengthsAreLimited(int nameLength, int numberLength, String status) throws Exception {
        String name = "a".repeat(nameLength);
        String number = "1".repeat(numberLength);

        putAccount(token, json(name, number, "A", PASSWORD))
                .andExpect(jsonPath("$.status").value(status));
        putAccount(token, json("TPBank", number, name, PASSWORD))
                .andExpect(jsonPath("$.status").value(status));
    }

    @Test
    void instructorsOnlySeeTheirOwnAccount() throws Exception {
        save(token, NUMBER, PASSWORD);

        assertThat(JsonPath.<Object>read(body(viewAccount(logIn(otherInstructor))), "$.data"))
                .isNull();
    }

    @Test
    void onlyInstructorsCanViewAndChange() throws Exception {
        expectOnlyFor("INSTRUCTOR", HttpMethod.GET, ACCOUNT, "");
        expectOnlyFor("INSTRUCTOR", HttpMethod.PUT, ACCOUNT, json("TPBank", NUMBER, "A", PASSWORD));

        assertThat(count("payout_account")).isZero();
    }

    @RepeatedTest(3)
    void twoFirstSavesAtOnceBothSucceed() throws Exception {
        assertThat(errorsWhenSentAtOnce(() -> save(token, "111111", PASSWORD), () -> save(token, "222222", PASSWORD)))
                .containsOnlyNulls();

        assertThat(count("payout_account")).isEqualTo(1);
    }

    @Test
    void anInstructorWithOnlyAnAccountCanBeDeleted() throws Exception {
        saveAccount(otherInstructor, NUMBER);

        mockMvc.perform(delete("/api/v1/admin/users/" + idOf(otherInstructor)).with(asStaff("admin-" + code)))
                .andExpect(jsonPath("$.status").value("204"));

        assertThat(count("payout_account")).isZero();
    }

    @Test
    void theLogsContainNoAccountNumberAndNoPassword(CapturedOutput output) throws Exception {
        save(token, NUMBER, PASSWORD);
        save(token, NUMBER, WRONG_PASSWORD);
        save(token, "0123499999-X", PASSWORD);
        viewAccount(token);

        assertThat(output.getAll()).doesNotContain(NUMBER, PASSWORD, WRONG_PASSWORD);
    }

    private ResultActions save(String token, String number, String password) throws Exception {
        return putAccount(token, json("TPBank", number, "NGUYEN VAN A", password));
    }

    private ResultActions putAccount(String token, String json) throws Exception {
        return mockMvc.perform(put(ACCOUNT)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .header("Authorization", "Bearer " + token));
    }

    private ResultActions viewAccount(String token) throws Exception {
        return mockMvc.perform(get(ACCOUNT).header("Authorization", "Bearer " + token));
    }

    private ResultActions changePassword(String token, String password) throws Exception {
        return mockMvc.perform(put("/api/v1/admin/users/password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"current_password": "%s", "new_password": "%s"}""".formatted(password, "changed-secret"))
                .header("Authorization", "Bearer " + token));
    }

    private static String json(String bank, String number, String name, String password) {
        return """
                {"bank_name": "%s", "account_number": "%s", "account_name": "%s", "current_password": "%s"}
                """.formatted(bank, number, name, password);
    }

    private String logIn(String email) throws Exception {
        transaction.executeWithoutResult(_ -> {
            User user = entityManager.find(User.class, idOf(email));
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setGender(EGender.FEMALE);
            user.setDateOfBirth(LocalDate.EPOCH);
        });
        return JsonPath.read(
                body(mockMvc.perform(post("/api/v1/auth/login")
                        .header(SignInSites.HEADER, siteOf(email))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}""".formatted(email, PASSWORD)))),
                "$.data.token");
    }
}
