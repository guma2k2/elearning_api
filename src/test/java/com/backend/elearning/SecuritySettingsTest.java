package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** Admins view and change the password policy and the login lockout (spec 008). */
class SecuritySettingsTest extends CourseApiTest {

    private static final String PASSWORD = "secret-1";

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    private String admin;
    private String otherAdmin;

    enum Group {
        PASSWORD_POLICY(
                "password-policy",
                fields(true, 8, 64, false, false, false, false),
                fields(true, 10, 40, true, false, true, false)),
        ACCOUNT_LOCKOUT("account-lockout", lockout(true, 10, 15, 15), lockout(true, 5, 60, 30));

        private final String path;
        private final Map<String, Object> defaults;
        private final Map<String, Object> changed;

        Group(String path, Map<String, Object> defaults, Map<String, Object> changed) {
            this.path = "/api/v1/admin/settings/" + path;
            this.defaults = defaults;
            this.changed = changed;
        }

        private static Map<String, Object> fields(
                boolean enabled, int min, int max, boolean upper, boolean lower, boolean number, boolean special) {
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("enabled", enabled);
            fields.put("min_length", min);
            fields.put("max_length", max);
            fields.put("require_uppercase", upper);
            fields.put("require_lowercase", lower);
            fields.put("require_number", number);
            fields.put("require_special", special);
            return fields;
        }

        private static Map<String, Object> lockout(boolean enabled, int threshold, int lockout, int resetAfter) {
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("enabled", enabled);
            fields.put("threshold", threshold);
            fields.put("lockout_minutes", lockout);
            fields.put("reset_after_minutes", resetAfter);
            return fields;
        }
    }

    @BeforeEach
    void logInAdmins() throws Exception {
        admin = logIn(owner, ERole.ROLE_ADMIN);
        otherAdmin = logIn(otherInstructor, ERole.ROLE_ADMIN);
    }

    /** Other test classes use the same database. */
    @AfterEach
    void deleteSettings() {
        jdbcTemplate.update("delete from setting");
    }

    @ParameterizedTest
    @EnumSource(Group.class)
    void withoutARowTheDefaultsAreReturned(Group group) throws Exception {
        assertThat(data(view(group, admin))).isEqualTo(group.defaults);

        assertThat(rows()).isZero();
    }

    @ParameterizedTest
    @EnumSource(Group.class)
    void aChangeIsSavedWithTheAdminWhoMadeIt(Group group) throws Exception {
        assertThat(data(save(group, admin, group.changed))).isEqualTo(group.changed);

        assertThat(data(view(group, admin))).isEqualTo(group.changed);
        Map<String, Object> created = row(group);
        assertThat(created).containsEntry("updated_by", idOf(owner)).containsEntry("type", "jsonb");
        assertThat(created.get("created_at")).isNotNull().isEqualTo(created.get("updated_at"));
        assertThat(fieldsOf(created)).isEqualTo(group.changed);

        assertThat(data(save(group, otherAdmin, group.defaults))).isEqualTo(group.defaults);

        Map<String, Object> updated = row(group);
        assertThat(updated).containsEntry("updated_by", idOf(otherInstructor));
        assertThat(updated.get("created_at")).isEqualTo(created.get("created_at"));
        assertThat(updated.get("updated_at")).isNotEqualTo(created.get("updated_at"));
        assertThat(fieldsOf(updated)).isEqualTo(group.defaults);
    }

    @ParameterizedTest
    @EnumSource(Group.class)
    void aGroupThatIsTurnedOffKeepsItsOtherValues(Group group) throws Exception {
        Map<String, Object> turnedOff = with(group.changed, "enabled", false);

        save(group, admin, turnedOff);

        assertThat(data(view(group, admin))).isEqualTo(turnedOff);
    }

    @ParameterizedTest
    @EnumSource(Group.class)
    void onlyAdminsCanViewAndChange(Group group) throws Exception {
        String student = studentToken();
        String instructor = logIn(otherInstructor, ERole.ROLE_INSTRUCTOR);

        for (String token : List.of(student, instructor)) {
            expectError(view(group, token), "403", ErrorCode.UNAUTHORIZED);
            expectError(save(group, token, group.changed), "403", ErrorCode.UNAUTHORIZED);
        }
        expectError(mockMvc.perform(get(group.path)), "401", ErrorCode.UNAUTHENTICATED);
        expectError(mockMvc.perform(withBody(put(group.path), group.changed)), "401", ErrorCode.UNAUTHENTICATED);

        assertThat(rows()).isZero();
    }

    static Stream<Arguments> everyField() {
        return Stream.of(Group.values())
                .flatMap(group -> group.defaults.keySet().stream().map(field -> Arguments.of(group, field)));
    }

    @ParameterizedTest
    @MethodSource("everyField")
    void everyFieldIsRequired_alsoWhenTheGroupIsOff(Group group, String field) throws Exception {
        for (boolean enabled : List.of(true, false)) {
            Map<String, Object> missing = with(group.changed, "enabled", enabled);
            missing.remove(field);

            expectError(save(group, admin, missing), "400", ErrorCode.BAD_REQUEST);
            expectError(
                    save(group, admin, with(with(group.changed, "enabled", enabled), field, null)),
                    "400",
                    ErrorCode.BAD_REQUEST);
        }

        assertThat(rows()).isZero();
    }

    @ParameterizedTest
    @CsvSource({"7, 64", "41, 40", "8, 73", "73, 73", "8, 7"})
    void passwordLengthsOutsideTheLimitsAreRefused(int minLength, int maxLength) throws Exception {
        expectRefused(Group.PASSWORD_POLICY, Map.of("min_length", minLength, "max_length", maxLength));
    }

    @ParameterizedTest
    @CsvSource({"8, 8", "8, 72", "72, 72"})
    void passwordLengthsAtTheLimitsAreAccepted(int minLength, int maxLength) throws Exception {
        expectAccepted(Group.PASSWORD_POLICY, Map.of("min_length", minLength, "max_length", maxLength));
    }

    @ParameterizedTest
    @CsvSource({"4, 15, 15", "21, 15, 15", "10, 0, 1", "10, 0, 0", "10, 1441, 15", "10, 15, 0", "10, 15, 16"})
    void lockoutValuesOutsideTheLimitsAreRefused(int threshold, int lockout, int resetAfter) throws Exception {
        expectRefused(
                Group.ACCOUNT_LOCKOUT,
                Map.of("threshold", threshold, "lockout_minutes", lockout, "reset_after_minutes", resetAfter));
    }

    @ParameterizedTest
    @CsvSource({"5, 1, 1", "20, 1440, 1440", "10, 1440, 1"})
    void lockoutValuesAtTheLimitsAreAccepted(int threshold, int lockout, int resetAfter) throws Exception {
        expectAccepted(
                Group.ACCOUNT_LOCKOUT,
                Map.of("threshold", threshold, "lockout_minutes", lockout, "reset_after_minutes", resetAfter));
    }

    @Test
    void theAdminWhoMadeAChangeCanBeDeleted() throws Exception {
        Long deletedId = idOf(otherInstructor);
        save(Group.ACCOUNT_LOCKOUT, otherAdmin, Group.ACCOUNT_LOCKOUT.changed);

        mockMvc.perform(authorized(delete("/api/v1/admin/users/" + deletedId), admin))
                .andExpect(jsonPath("$.status").value("204"));

        assertThat(data(view(Group.ACCOUNT_LOCKOUT, admin))).isEqualTo(Group.ACCOUNT_LOCKOUT.changed);
        assertThat(row(Group.ACCOUNT_LOCKOUT)).containsEntry("updated_by", deletedId);
    }

    /** Both requests find no row, because the first one is not committed yet. */
    @Test
    void twoFirstSavesAtOnceBothSucceed() throws Exception {
        Group group = Group.ACCOUNT_LOCKOUT;
        List<Callable<ResultActions>> requests =
                List.of(() -> save(group, admin, group.changed), () -> save(group, otherAdmin, group.defaults));

        List<Future<ResultActions>> responses = sendDuringFirstSave(group, requests);

        assertThat(data(responses.getFirst().get())).isEqualTo(group.changed);
        assertThat(data(responses.getLast().get())).isEqualTo(group.defaults);
        assertThat(rows()).isEqualTo(1);
        assertThat(data(view(group, admin))).isIn(group.changed, group.defaults);
    }

    @Test
    void savesOfDifferentGroupsAtOnceBothStay() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Future<ResultActions> response : executor.invokeAll(List.<Callable<ResultActions>>of(
                    () -> save(Group.PASSWORD_POLICY, admin, Group.PASSWORD_POLICY.changed),
                    () -> save(Group.ACCOUNT_LOCKOUT, otherAdmin, Group.ACCOUNT_LOCKOUT.changed)))) {
                response.get().andExpect(jsonPath("$.status").value("200"));
            }
        }

        for (Group group : Group.values()) {
            assertThat(data(view(group, admin))).isEqualTo(group.changed);
        }
    }

    private List<Future<ResultActions>> sendDuringFirstSave(Group group, List<Callable<ResultActions>> requests) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return transaction.execute(_ -> {
                jdbcTemplate.update("""
                        insert into setting (key, value, created_at, updated_at, updated_by)
                        values (?, '{}', now(), now(), 1)""", group.name());
                List<Future<ResultActions>> responses =
                        requests.stream().map(executor::submit).toList();
                await().atMost(Duration.ofSeconds(10))
                        .until(() -> jdbcTemplate.queryForObject(
                                        "select count(distinct pid) from pg_locks where not granted", Integer.class)
                                == requests.size());
                return responses;
            });
        }
    }

    private void expectRefused(Group group, Map<String, Object> values) throws Exception {
        for (boolean enabled : List.of(true, false)) {
            Map<String, Object> request = with(group.defaults, "enabled", enabled);
            request.putAll(values);

            expectError(save(group, admin, request), "400", ErrorCode.BAD_REQUEST);
        }
        assertThat(rows()).isZero();
    }

    private void expectAccepted(Group group, Map<String, Object> values) throws Exception {
        Map<String, Object> request = new LinkedHashMap<>(group.defaults);
        request.putAll(values);

        assertThat(data(save(group, admin, request))).isEqualTo(request);
    }

    private static Map<String, Object> with(Map<String, Object> fields, String field, Object value) {
        Map<String, Object> changed = new LinkedHashMap<>(fields);
        changed.put(field, value);
        return changed;
    }

    private ResultActions view(Group group, String token) throws Exception {
        return mockMvc.perform(authorized(get(group.path), token));
    }

    private ResultActions save(Group group, String token, Map<String, Object> fields) throws Exception {
        return mockMvc.perform(authorized(withBody(put(group.path), fields), token));
    }

    private MockHttpServletRequestBuilder withBody(MockHttpServletRequestBuilder request, Map<String, Object> fields) {
        return request.contentType(MediaType.APPLICATION_JSON).content(jsonMapper.writeValueAsString(fields));
    }

    private static MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }

    private static Map<String, Object> data(ResultActions result) throws Exception {
        return JsonPath.read(
                result.andExpect(jsonPath("$.status").value("200"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.data");
    }

    private int rows() {
        return jdbcTemplate.queryForObject("select count(*) from setting", Integer.class);
    }

    private Map<String, Object> row(Group group) {
        return jdbcTemplate.queryForMap(
                "select value::text as value, pg_typeof(value)::text as type, created_at, updated_at, updated_by from setting where key = ?",
                group.name());
    }

    private static Map<String, Object> fieldsOf(Map<String, Object> row) {
        return JsonPath.read((String) row.get("value"), "$");
    }

    private Long idOf(String staffEmail) {
        return jdbcTemplate.queryForObject("select id from \"user\" where email = ?", Long.class, staffEmail);
    }

    private String studentToken() throws Exception {
        transaction.executeWithoutResult(_ -> findStudent(otherStudent).setPassword(passwordEncoder.encode(PASSWORD)));
        return login(otherStudent);
    }

    private String logIn(String staffEmail, ERole role) throws Exception {
        transaction.executeWithoutResult(_ -> {
            User user = entityManager.find(User.class, idOf(staffEmail));
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setRole(role);
            user.setGender(EGender.FEMALE);
            user.setDateOfBirth(LocalDate.EPOCH);
        });
        return login(staffEmail);
    }

    private String login(String email) throws Exception {
        return JsonPath.read(
                mockMvc.perform(post("/api/v1/auth/login")
                                .header(SignInSites.HEADER, siteOf(email))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"email": "%s", "password": "%s"}""".formatted(email, PASSWORD)))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.data.token");
    }
}
