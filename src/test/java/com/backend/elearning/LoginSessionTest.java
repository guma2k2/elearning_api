package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Logs in for real and checks which tokens keep working (spec 005). */
class LoginSessionTest extends CourseApiTest {

    private static final String PASSWORD = "secret-1";
    private static final String PHONE = "Phone";
    private static final String LAPTOP = "Laptop";
    private static final String SESSIONS = "/api/v1/sessions";

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JWTUtil jwtUtil;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setPasswords() {
        transaction.executeWithoutResult(_ -> {
            findStudent(otherStudent).setPassword(passwordEncoder.encode(PASSWORD));
            for (String email : new String[] {owner, otherInstructor}) {
                User user = findStaff(email);
                user.setPassword(passwordEncoder.encode(PASSWORD));
                user.setGender(EGender.FEMALE);
                user.setDateOfBirth(LocalDate.EPOCH);
            }
            findStaff(otherInstructor).setRole(ERole.ROLE_ADMIN);
            // The staff update accepts only valid addresses.
            findStaff(owner).setEmail(owner + "@example.com");
            findStaff(otherInstructor).setEmail(otherInstructor + "@example.com");
        });
        owner += "@example.com";
        otherInstructor += "@example.com";
    }

    @Test
    void everyLoginCreatesOneSessionThatWorks() throws Exception {
        String student = logIn(otherStudent, PHONE);
        String staff = logIn(owner, LAPTOP);

        expectWorks(student);
        expectWorks(staff);
        assertThat(jdbcTemplate.queryForList(
                        "select user_agent from session s join student a on a.id = s.student_id where a.email = ?",
                        String.class,
                        otherStudent))
                .containsExactly(PHONE);
        assertThat(jdbcTemplate.queryForList(
                        "select user_agent from session s join \"user\" a on a.id = s.user_id where a.email = ?",
                        String.class,
                        owner))
                .containsExactly(LAPTOP);
    }

    @Test
    void logoutEndsOnlyTheCurrentSession() throws Exception {
        for (String email : new String[] {otherStudent, owner}) {
            String phone = logIn(email, PHONE);
            String laptop = logIn(email, LAPTOP);

            logOut(phone);

            expectInvalid(phone);
            expectWorks(laptop);
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "malformed"})
    void logoutSucceedsWithoutAUsableToken(String token) throws Exception {
        logOut(token);
    }

    @Test
    void logoutSucceedsWhenTheSessionHasAlreadyEnded() throws Exception {
        String token = logIn(owner, PHONE);

        logOut(token);
        logOut(token);
    }

    @Test
    void listShowsOnlyTheOwnActiveSessions() throws Exception {
        for (String email : new String[] {otherStudent, owner}) {
            String ended = logIn(email, "Ended");
            logOut(ended);
            String expired = logIn(email, "Expired");
            jdbcTemplate.update("update session set expires_at = now() where user_agent = 'Expired'");
            logIn(otherInstructor, "Someone else");
            String phone = logIn(email, PHONE);
            String laptop = logIn(email, LAPTOP);

            String response = list(phone)
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data[*].user_agent").value(contains(LAPTOP, PHONE)))
                    .andExpect(jsonPath("$.data[*].current").value(contains(false, true)))
                    .andExpect(jsonPath("$.data[0].id").isNotEmpty())
                    .andExpect(jsonPath("$.data[0].ip_address").value("127.0.0.1"))
                    .andExpect(jsonPath("$.data[0].last_seen_at").isNotEmpty())
                    .andExpect(jsonPath("$.data[0].length()").value(7))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            Instant createdAt = Instant.parse(JsonPath.read(response, "$.data[0].created_at"));
            Instant expiresAt = Instant.parse(JsonPath.read(response, "$.data[0].expires_at"));
            assertThat(Duration.between(createdAt, expiresAt)).isCloseTo(Duration.ofDays(15), Duration.ofSeconds(5));
            assertThat(response).doesNotContain(phone, laptop);
            expectInvalid(ended);
            expectInvalid(expired);
        }
    }

    @Test
    void oneDeviceCanBeLoggedOut() throws Exception {
        for (String email : new String[] {otherStudent, owner}) {
            String phone = logIn(email, PHONE);
            String laptop = logIn(email, LAPTOP);

            endSession(laptop, idOf(phone)).andExpect(jsonPath("$.status").value("204"));

            expectInvalid(phone);
            expectWorks(laptop);
            expectError(endSession(laptop, idOf(phone)), "400", ErrorCode.SESSION_NOT_FOUND);
        }
    }

    @Test
    void theCurrentDeviceCanBeLoggedOutById() throws Exception {
        String token = logIn(owner, PHONE);

        endSession(token, idOf(token)).andExpect(jsonPath("$.status").value("204"));

        expectInvalid(token);
    }

    @Test
    void otherDevicesCanBeLoggedOutTogether() throws Exception {
        String someoneElse = logIn(otherInstructor, PHONE);
        for (String email : new String[] {otherStudent, owner}) {
            String phone = logIn(email, PHONE);
            String tablet = logIn(email, "Tablet");
            String laptop = logIn(email, LAPTOP);

            endOthers(laptop).andExpect(jsonPath("$.status").value("204"));

            expectInvalid(phone);
            expectInvalid(tablet);
            expectWorks(laptop);
            endOthers(laptop).andExpect(jsonPath("$.status").value("204"));
        }
        expectWorks(someoneElse);
    }

    @Test
    void sessionsOfOthersAndUnknownOnesCannotBeEnded() throws Exception {
        String student = logIn(otherStudent, PHONE);
        String staff = logIn(owner, PHONE);
        String message = ErrorCode.SESSION_NOT_FOUND.getMessage();

        for (String id : new String[] {idOf(student), UUID.randomUUID().toString(), "42", "not-an-id"}) {
            expectError(
                    endSession(staff, id).andExpect(jsonPath("$.message").value(message)),
                    "400",
                    ErrorCode.SESSION_NOT_FOUND);
        }

        expectWorks(student);
        expectWorks(staff);
    }

    @Test
    void sessionEndpointsNeedALogin() throws Exception {
        expectError(mockMvc.perform(get(SESSIONS)), "401", ErrorCode.UNAUTHENTICATED);
        expectError(mockMvc.perform(delete(SESSIONS)), "401", ErrorCode.UNAUTHENTICATED);
        expectError(mockMvc.perform(delete(SESSIONS + "/" + UUID.randomUUID())), "401", ErrorCode.UNAUTHENTICATED);
    }

    @Test
    void endingOneSessionTwiceAtOnceNeverFailsUnexpectedly() throws Exception {
        String phone = logIn(owner, PHONE);
        String laptop = logIn(owner, LAPTOP);
        String id = idOf(phone);

        List<String> results = new ArrayList<>();
        for (Future<ResultActions> response : sendWhileLocked(
                "select id from session where id = '" + id + "' for update",
                () -> endSession(laptop, id),
                () -> endSession(laptop, id))) {
            results.add(JsonPath.read(response.get().andReturn().getResponse().getContentAsString(), "$.status"));
        }

        assertThat(results).containsExactlyInAnyOrder("204", "400");
    }

    @Test
    void staffChangingTheirOwnPasswordKeepOnlyTheCurrentSession() throws Exception {
        for (String email : new String[] {owner, otherInstructor}) {
            String phone = logIn(email, PHONE);
            String laptop = logIn(email, LAPTOP);

            mockMvc.perform(put("/api/v1/admin/users/password")
                            .header("Authorization", "Bearer " + laptop)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"current_password": "%s", "new_password": "secret-2"}""".formatted(PASSWORD)))
                    .andExpect(jsonPath("$.status").value("204"));

            expectWorks(laptop);
            expectInvalid(phone);
        }
    }

    @Test
    void adminChangingAPasswordEndsEverySessionOfThatUserOnly() throws Exception {
        String admin = logIn(otherInstructor, LAPTOP);
        String phone = logIn(owner, PHONE);
        String laptop = logIn(owner, LAPTOP);

        updateStaff(admin, owner, owner, "secret-2", true)
                .andExpect(jsonPath("$.status").value("200"));

        expectInvalid(phone);
        expectInvalid(laptop);
        expectWorks(admin);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "secret-2"})
    void adminChangingAnEmailEndsEverySessionOfThatUser(String newPassword) throws Exception {
        String admin = logIn(otherInstructor, LAPTOP);
        String phone = logIn(owner, PHONE);
        String laptop = logIn(owner, LAPTOP);
        String newEmail = "new-" + owner;

        updateStaff(admin, owner, newEmail, newPassword, true)
                .andExpect(jsonPath("$.status").value("200"));

        // Restores the email, so the tokens can only fail because their sessions have ended.
        jdbcTemplate.update("update \"user\" set email = ? where email = ?", owner, newEmail);
        expectInvalid(phone);
        expectInvalid(laptop);
    }

    @Test
    void otherStaffUpdatesEndNoSession() throws Exception {
        String admin = logIn(otherInstructor, LAPTOP);
        String token = logIn(owner, PHONE);

        for (String editor : List.of(token, admin)) {
            updateStaff(editor, owner, owner, "", true)
                    .andExpect(jsonPath("$.data.first_name").value("Changed"));
        }

        expectWorks(token);
    }

    /** The role of an account never changes, so an old client that still sends one ends no session (spec 018, rule 1). */
    @Test
    void aRoleInAnUpdateIsIgnoredAndEndsNoSession() throws Exception {
        String admin = logIn(otherInstructor, LAPTOP);
        String token = logIn(owner, PHONE);

        mockMvc.perform(staffUpdate(admin, owner, owner, "", true, ERole.ROLE_ADMIN))
                .andExpect(jsonPath("$.data.first_name").value("Changed"))
                .andExpect(jsonPath("$.data.role").value("ROLE_INSTRUCTOR"));

        assertThat(findStaff(owner).getRole()).isEqualTo(ERole.ROLE_INSTRUCTOR);
        expectWorks(token);
    }

    @Test
    void refusedChangesOfTheOwnAccountEndNoSession() throws Exception {
        String admin = logIn(otherInstructor, LAPTOP);
        Long id = findStaff(otherInstructor).getId();

        for (MockHttpServletRequestBuilder request : List.of(
                put("/api/v1/admin/users/{id}/status/false", id).header("Authorization", "Bearer " + admin),
                delete("/api/v1/admin/users/{id}", id).header("Authorization", "Bearer " + admin),
                staffUpdate(admin, otherInstructor, otherInstructor, "", false, ERole.ROLE_ADMIN))) {
            expectError(mockMvc.perform(request), "400", ErrorCode.OWN_ACCOUNT_NOT_ALLOWED);
            expectWorks(admin);
        }
    }

    @Test
    void deactivationEndsSessionsForGood() throws Exception {
        String admin = logIn(otherInstructor, LAPTOP);
        String student = logIn(otherStudent, PHONE);
        String staff = logIn(owner, PHONE);
        Long studentId = findStudent(otherStudent).getId();
        Long staffId = findStaff(owner).getId();

        setStatus(admin, "students", studentId, false);
        setStatus(admin, "users", staffId, false);
        expectInvalid(student);
        expectInvalid(staff);

        setStatus(admin, "students", studentId, true);
        setStatus(admin, "users", staffId, true);
        expectInvalid(student);
        expectInvalid(staff);
        expectWorks(logIn(otherStudent, PHONE));
        expectWorks(logIn(owner, PHONE));
    }

    @Test
    void deactivationThroughTheStaffUpdateEndsSessionsForGood() throws Exception {
        String admin = logIn(otherInstructor, LAPTOP);
        String staff = logIn(owner, PHONE);

        updateStaff(admin, owner, owner, "", false)
                .andExpect(jsonPath("$.data.active").value(false));
        updateStaff(admin, owner, owner, "", true)
                .andExpect(jsonPath("$.data.active").value(true));

        expectInvalid(staff);
    }

    @Test
    void staffWithSessionsAndNoCoursesCanBeDeleted() throws Exception {
        transaction.executeWithoutResult(_ -> findStaff(owner).setRole(ERole.ROLE_ADMIN));
        String admin = logIn(owner, LAPTOP);
        String deleted = logIn(otherInstructor, PHONE);

        mockMvc.perform(delete("/api/v1/admin/users/"
                                + findStaff(otherInstructor).getId())
                        .header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.status").value("204"));

        expectInvalid(deleted);
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from session where id = ?::uuid",
                        Integer.class,
                        jwtUtil.getSessionId(deleted)))
                .isZero();
    }

    /** The old password is still correct when it is checked, so only the check after the lock can stop the login. */
    @Test
    void loginFails_whenThePasswordChangesWhileItIsRunning() throws Exception {
        String changed = passwordEncoder.encode("secret-2");
        List<Future<ResultActions>> student = sendWhileLocked(
                "update student set password = '" + changed + "' where email = '" + otherStudent + "' returning id",
                () -> sendLogin(otherStudent, PHONE));
        List<Future<ResultActions>> staff = sendWhileLocked(
                "update \"user\" set password = '" + changed + "' where email = '" + owner + "' returning id",
                () -> sendLogin(owner, PHONE));

        expectError(student.getFirst().get(), "400", ErrorCode.AUTH_ERROR);
        expectError(staff.getFirst().get(), "400", ErrorCode.AUTH_ERROR);
    }

    @Test
    void loginFails_whenTheAccountIsDeactivatedWhileItIsRunning() throws Exception {
        List<Future<ResultActions>> login = sendWhileLocked(
                "update student set active = false where email = '" + otherStudent + "' returning id",
                () -> sendLogin(otherStudent, PHONE));

        expectError(login.getFirst().get(), "400", ErrorCode.ACCOUNT_DISABLED);
    }

    @Test
    void staffUpdateKeepsAPasswordAndStatusSavedAtTheSameTime() throws Exception {
        String token = logIn(owner, PHONE);

        List<Future<ResultActions>> update = sendWhileLocked(
                "update \"user\" set password = 'changed', active = false where email = '" + owner + "' returning id",
                () -> updateStaff(token, owner, owner, "", true));

        update.getFirst().get().andExpect(jsonPath("$.data.first_name").value("Changed"));
        assertThat(jdbcTemplate.queryForMap("select password, active from \"user\" where email = ?", owner))
                .containsEntry("password", "changed")
                .containsEntry("active", false);
    }

    /** Sends the requests while the rows of the statement are locked, and commits once all of them wait. */
    @SafeVarargs
    private List<Future<ResultActions>> sendWhileLocked(String statement, Callable<ResultActions>... requests) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return transaction.execute(_ -> {
                assertThat(jdbcTemplate.queryForList(statement)).hasSize(1);
                List<Future<ResultActions>> responses =
                        Arrays.stream(requests).map(executor::submit).toList();
                await().atMost(Duration.ofSeconds(10))
                        .until(() -> jdbcTemplate.queryForObject(
                                        "select count(*) from pg_stat_activity where wait_event_type = 'Lock'",
                                        Integer.class)
                                == requests.length);
                return responses;
            });
        }
    }

    private ResultActions updateStaff(String token, String email, String newEmail, String password, boolean active)
            throws Exception {
        return mockMvc.perform(staffUpdate(
                token, email, newEmail, password, active, findStaff(email).getRole()));
    }

    private MockHttpServletRequestBuilder staffUpdate(
            String token, String email, String newEmail, String password, boolean active, ERole role) {
        return put("/api/v1/admin/users/" + findStaff(email).getId())
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "first_name": "Changed", "last_name": "Name", "password": "%s",
                         "gender": "FEMALE", "active": %s, "day": 1, "month": 1, "year": 1990, "role": "%s"}
                        """.formatted(newEmail, password, active, role));
    }

    private void setStatus(String admin, String accounts, Long id, boolean active) throws Exception {
        mockMvc.perform(put("/api/v1/admin/%s/%s/status/%s".formatted(accounts, id, active))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.status").value("204"));
    }

    private ResultActions list(String token) throws Exception {
        return mockMvc.perform(get(SESSIONS).header("Authorization", "Bearer " + token));
    }

    private ResultActions endSession(String token, String id) throws Exception {
        return mockMvc.perform(delete(SESSIONS + "/" + id).header("Authorization", "Bearer " + token));
    }

    private ResultActions endOthers(String token) throws Exception {
        return mockMvc.perform(delete(SESSIONS).header("Authorization", "Bearer " + token));
    }

    private String idOf(String token) {
        return jwtUtil.getSessionId(token).toString();
    }

    private ResultActions sendLogin(String email, String userAgent) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .header(SignInSites.HEADER, siteOf(email))
                .header("User-Agent", userAgent)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}""".formatted(email, PASSWORD)));
    }

    private String logIn(String email, String userAgent) throws Exception {
        String response = sendLogin(email, userAgent)
                .andExpect(jsonPath("$.status").value("200"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(response, "$.data.token");
    }

    private void logOut(String token) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/v1/auth/logout");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        mockMvc.perform(request).andExpect(status().isOk()).andExpect(content().string(""));
    }

    /** Open to every logged-in account. */
    private ResultActions send(String token) throws Exception {
        return mockMvc.perform(
                get("/api/v1/courses/" + courseId + "/learn").header("Authorization", "Bearer " + token));
    }

    private void expectWorks(String token) throws Exception {
        send(token).andExpect(jsonPath("$.status").value(not("401")));
    }

    private void expectInvalid(String token) throws Exception {
        expectError(send(token), "401", ErrorCode.INVALID_TOKEN);
    }
}
