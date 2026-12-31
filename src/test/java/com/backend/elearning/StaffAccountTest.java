package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

/** Staff change their own password and email only with their current password (spec 006). */
@Import(RedisTestConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class StaffAccountTest extends CourseApiTest {

    private static final String PASSWORD = "current-secret";
    private static final String NEW_PASSWORD = "changed-secret";
    private static final String WRONG_PASSWORD = "mistaken-secret";
    private static final int ATTEMPT_LIMIT = 10;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private StringRedisTemplate redisTemplate;

    private User instructor;
    private User admin;
    private User otherStaff;
    private String studentEmail;
    private String newEmail;

    /** The two changes that need the current password. */
    enum Change {
        PASSWORD,
        EMAIL
    }

    @BeforeEach
    void createAccounts() {
        redisTemplate.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
        String suffix = UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        studentEmail = "student-" + suffix;
        newEmail = "new-" + suffix;
        instructor = staff("teacher-" + suffix, ERole.ROLE_INSTRUCTOR);
        admin = staff("admin-" + suffix, ERole.ROLE_ADMIN);
        otherStaff = staff("colleague-" + suffix, ERole.ROLE_INSTRUCTOR);
        transaction.executeWithoutResult(_ -> {
            entityManager.persist(instructor);
            entityManager.persist(admin);
            entityManager.persist(otherStaff);
            entityManager.persist(Student.builder()
                    .email(studentEmail)
                    .password("")
                    .active(true)
                    .emailVerified(true)
                    .build());
        });
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void studentsCannotUseTheStaffEndpoints(Change change) throws Exception {
        ResultActions result = mockMvc.perform(put(path(change))
                .with(as(studentEmail, "STUDENT"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(change, PASSWORD)));

        expectError(result, "403", ErrorCode.UNAUTHORIZED);
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void anonymousCallersCannotUseTheStaffEndpoints(Change change) throws Exception {
        ResultActions result = mockMvc.perform(
                put(path(change)).contentType(MediaType.APPLICATION_JSON).content(body(change, PASSWORD)));

        expectError(result, "401", ErrorCode.UNAUTHENTICATED);
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void wrongCurrentPasswordChangesNothing(Change change) throws Exception {
        String token = tokenOf(instructor);
        List<Object> before = row(instructor);

        expectError(send(change, token, WRONG_PASSWORD), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);

        assertThat(row(instructor)).isEqualTo(before);
        expectAccepted(instructor, token);
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void missingCurrentPasswordChangesNothingAndUsesNoAttempt(Change change) throws Exception {
        String token = tokenOf(instructor);
        List<Object> before = row(instructor);
        String withoutCurrentPassword = "{\"%s\": \"%s\"}".formatted(newField(change), newValue(change));

        for (int i = 0; i < ATTEMPT_LIMIT; i++) {
            expectError(putJson(path(change), token, withoutCurrentPassword), "400", ErrorCode.BAD_REQUEST);
        }
        expectError(send(change, token, ""), "400", ErrorCode.BAD_REQUEST);
        expectError(send(change, token, "   "), "400", ErrorCode.BAD_REQUEST);

        assertThat(row(instructor)).isEqualTo(before);
        expectNoContent(send(change, token, PASSWORD));
    }

    @Test
    void tooManyAttemptsBlockBothChangesButNotTheLoginOrOtherStaff() throws Exception {
        String token = tokenOf(instructor);
        String otherToken = tokenOf(otherStaff);
        List<Object> before = row(instructor);
        for (int i = 0; i < ATTEMPT_LIMIT; i++) {
            Change change = i % 2 == 0 ? Change.PASSWORD : Change.EMAIL;
            expectError(send(change, token, WRONG_PASSWORD), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }

        for (Change change : Change.values()) {
            expectError(send(change, token, WRONG_PASSWORD), "429", ErrorCode.TOO_MANY_REQUESTS);
            expectError(send(change, token, PASSWORD), "429", ErrorCode.TOO_MANY_REQUESTS);
        }

        assertThat(row(instructor)).isEqualTo(before);
        expectLogin(instructor.getEmail(), PASSWORD);
        expectNoContent(send(Change.PASSWORD, otherToken, PASSWORD));
    }

    @Test
    void failedLoginsDoNotBlockAChange() throws Exception {
        String token = tokenOf(instructor);
        for (int i = 0; i < ATTEMPT_LIMIT; i++) {
            login(instructor.getEmail(), WRONG_PASSWORD);
        }
        expectError(login(instructor.getEmail(), PASSWORD), "429", ErrorCode.ACCOUNT_LOCKED);

        expectNoContent(send(Change.PASSWORD, token, PASSWORD));
    }

    @Test
    void aSuccessfulChangeResetsTheAttempts() throws Exception {
        String token = tokenOf(instructor);
        for (int i = 0; i < ATTEMPT_LIMIT - 1; i++) {
            send(Change.EMAIL, token, WRONG_PASSWORD);
        }

        expectNoContent(send(Change.PASSWORD, token, PASSWORD));

        for (int i = 0; i < ATTEMPT_LIMIT; i++) {
            expectError(send(Change.EMAIL, token, WRONG_PASSWORD), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }
    }

    @Test
    void wrongCurrentPasswordDoesNotTellThatAnEmailIsInUse() throws Exception {
        String token = tokenOf(instructor);

        expectError(
                changeEmail(token, WRONG_PASSWORD, otherStaff.getEmail()), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
    }

    @ParameterizedTest
    @EnumSource(
            value = ERole.class,
            names = {"ROLE_INSTRUCTOR", "ROLE_ADMIN"})
    void passwordChangeKeepsTheLoginAndReplacesThePassword(ERole role) throws Exception {
        User user = userWith(role);
        String token = tokenOf(user);
        List<Object> profileBefore = profile(user);
        List<Object> otherBefore = row(otherStaff);

        expectNoContent(changePassword(token, PASSWORD, NEW_PASSWORD));

        assertThat(profile(user)).isEqualTo(profileBefore);
        assertThat(row(otherStaff)).isEqualTo(otherBefore);
        expectLogin(user.getEmail(), NEW_PASSWORD);
        expectError(login(user.getEmail(), PASSWORD), "400", ErrorCode.AUTH_ERROR);
        expectAccepted(user, token);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"current_password\": \"current-secret\"}",
                "{\"current_password\": \"current-secret\", \"new_password\": \"\"}",
                "{\"current_password\": \"current-secret\", \"new_password\": \"        \"}"
            })
    void missingNewPasswordChangesNothing(String body) throws Exception {
        String token = tokenOf(instructor);
        List<Object> before = row(instructor);

        expectError(putJson(path(Change.PASSWORD), token, body), "400", ErrorCode.BAD_REQUEST);

        assertThat(row(instructor)).isEqualTo(before);
        expectNoContent(send(Change.PASSWORD, token, PASSWORD));
    }

    @ParameterizedTest
    @EnumSource(
            value = ERole.class,
            names = {"ROLE_INSTRUCTOR", "ROLE_ADMIN"})
    void emailChangeReplacesTheEmailAndEndsTheLogin(ERole role) throws Exception {
        User user = userWith(role);
        String token = tokenOf(user);
        List<Object> otherBefore = row(otherStaff);

        expectNoContent(changeEmail(token, PASSWORD, newEmail));

        expectError(updateStaff(token, user, newEmail, ""), "401", ErrorCode.INVALID_TOKEN);
        expectLogin(newEmail, PASSWORD);
        expectError(login(user.getEmail(), PASSWORD), "400", ErrorCode.AUTH_ERROR);
        assertThat(row(otherStaff)).isEqualTo(otherBefore);
    }

    @Test
    void emailChangeEndsEverySession() throws Exception {
        String token = tokenOf(instructor);
        String otherDevice = tokenOf(instructor);

        expectNoContent(changeEmail(token, PASSWORD, newEmail));

        // Restores the email, so the tokens can only fail because their sessions have ended.
        transaction.executeWithoutResult(
                _ -> entityManager.find(User.class, instructor.getId()).setEmail(instructor.getEmail()));
        for (String ended : List.of(token, otherDevice)) {
            expectError(updateStaff(ended, instructor, instructor.getEmail(), ""), "401", ErrorCode.INVALID_TOKEN);
        }
    }

    @Test
    void refusedChangesEndNoSession() throws Exception {
        String token = tokenOf(instructor);
        String otherDevice = tokenOf(instructor);

        for (Change change : Change.values()) {
            expectError(send(change, token, WRONG_PASSWORD), "400", ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }
        expectError(changeEmail(token, PASSWORD, studentEmail), "400", ErrorCode.USER_EMAIL_DUPLICATED);
        expectError(updateStaff(token, instructor, newEmail, NEW_PASSWORD), "400", ErrorCode.BAD_REQUEST);

        expectAccepted(instructor, token);
        expectAccepted(instructor, otherDevice);
    }

    @Test
    void emailOfAnotherAccountIsRejected() throws Exception {
        String token = tokenOf(instructor);
        List<Object> before = row(instructor);

        for (String taken : List.of(studentEmail, otherStaff.getEmail())) {
            for (String sameEmail : List.of(taken, taken.toUpperCase(Locale.ROOT))) {
                expectError(changeEmail(token, PASSWORD, sameEmail), "400", ErrorCode.USER_EMAIL_DUPLICATED);
            }
        }

        assertThat(row(instructor)).isEqualTo(before);
    }

    /** Only the checks for staff ignore case (spec 018, rule 11). */
    @Test
    void studentsCanStillRegisterWithATakenEmailInAnotherCase() throws Exception {
        for (String taken : List.of(studentEmail, otherStaff.getEmail())) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .header(SignInSites.HEADER, STUDENT_SITE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email": "%s", "first_name": "An", "last_name": "Le", "password": "%s"}
                                    """.formatted(taken.toUpperCase(Locale.ROOT), PASSWORD)))
                    .andExpect(jsonPath("$.status").value("200"));
        }
    }

    @Test
    void invalidOrUnchangedEmailIsRejected() throws Exception {
        String token = tokenOf(instructor);
        List<Object> before = row(instructor);
        String tooLong = "a".repeat(39) + "@example.com";

        expectError(
                putJson(path(Change.EMAIL), token, "{\"current_password\": \"%s\"}".formatted(PASSWORD)),
                "400",
                ErrorCode.BAD_REQUEST);
        for (String email : List.of("", " ", "not-an-email", tooLong, instructor.getEmail())) {
            expectError(changeEmail(token, PASSWORD, email), "400", ErrorCode.BAD_REQUEST);
        }

        assertThat(row(instructor)).isEqualTo(before);
        expectNoContent(send(Change.EMAIL, token, PASSWORD));
    }

    @Test
    void changeOfLetterCaseIsANewEmail() throws Exception {
        String otherCase = "T" + instructor.getEmail().substring(1);

        expectNoContent(changeEmail(tokenOf(instructor), PASSWORD, otherCase));

        assertThat(stored(instructor).getEmail()).isEqualTo(otherCase);
    }

    @ParameterizedTest
    @EnumSource(
            value = ERole.class,
            names = {"ROLE_INSTRUCTOR", "ROLE_ADMIN"})
    void staffUpdateCannotChangeTheOwnPasswordOrEmail(ERole role) throws Exception {
        User user = userWith(role);
        String token = tokenOf(user);
        List<Object> before = row(user);

        expectError(updateStaff(token, user, user.getEmail(), NEW_PASSWORD), "400", ErrorCode.BAD_REQUEST);
        expectError(updateStaff(token, user, newEmail, ""), "400", ErrorCode.BAD_REQUEST);
        expectError(updateStaff(token, user, otherStaff.getEmail(), ""), "400", ErrorCode.BAD_REQUEST);

        assertThat(row(user)).isEqualTo(before);
    }

    @Test
    void staffUpdateStillSavesTheOwnProfile() throws Exception {
        String token = tokenOf(instructor);
        String unchangedEmail = "\"email\": \"%s\", ".formatted(instructor.getEmail());

        for (String credentials : List.of(
                unchangedEmail + "\"password\": \"\", ",
                unchangedEmail + "\"password\": \"   \", ",
                "\"email\": null, \"password\": null, ",
                "")) {
            String firstName = UUID.randomUUID().toString().substring(0, 8);

            updateStaff(token, instructor, credentials, firstName, firstName + ".png")
                    .andExpect(jsonPath("$.status").value("200"));

            User stored = stored(instructor);
            assertThat(stored.getFirstName()).isEqualTo(firstName);
            assertThat(stored.getPhoto()).isEqualTo(firstName + ".png");
            assertThat(stored.getEmail()).isEqualTo(instructor.getEmail());
            assertThat(stored.getPassword()).isEqualTo(instructor.getPassword());
        }
    }

    @Test
    void adminStillChangesAnotherUsersPasswordAndEmail() throws Exception {
        updateStaff(tokenOf(admin), instructor, newEmail, NEW_PASSWORD)
                .andExpect(jsonPath("$.status").value("200"));

        expectLogin(newEmail, NEW_PASSWORD);
    }

    @Test
    void instructorCannotUpdateAnotherUser() throws Exception {
        List<Object> before = row(otherStaff);

        expectError(
                updateStaff(tokenOf(instructor), otherStaff, otherStaff.getEmail(), ""), "403", ErrorCode.UNAUTHORIZED);

        assertThat(row(otherStaff)).isEqualTo(before);
    }

    @Test
    void ownUpdateKeepsAPasswordAndStatusSavedAtTheSameTime() throws Exception {
        String token = tokenOf(instructor);

        sendDuring(
                        "update \"user\" set password = 'changed', active = false where id = :id",
                        instructor,
                        () -> updateStaff(token, instructor, instructor.getEmail(), ""))
                .andExpect(jsonPath("$.status").value("200"));

        assertThat(stored(instructor).getPassword()).isEqualTo("changed");
        assertThat(stored(instructor).isActive()).isFalse();
    }

    @Test
    void ownUpdateKeepsAnEmailSavedAtTheSameTime() throws Exception {
        String token = tokenOf(instructor);

        ResultActions result = sendDuring(
                "update \"user\" set email = '" + newEmail + "' where id = :id",
                instructor,
                () -> updateStaff(token, instructor, instructor.getEmail(), ""));

        expectError(result, "400", ErrorCode.BAD_REQUEST);
        assertThat(stored(instructor).getEmail()).isEqualTo(newEmail);
    }

    @Test
    void adminUpdateKeepsAPasswordSavedAtTheSameTime() throws Exception {
        String token = tokenOf(admin);

        sendDuring(
                        "update \"user\" set password = 'changed' where id = :id",
                        instructor,
                        () -> updateStaff(token, instructor, instructor.getEmail(), ""))
                .andExpect(jsonPath("$.status").value("200"));

        assertThat(stored(instructor).getPassword()).isEqualTo("changed");
    }

    @Test
    void adminWhoseEmailChangesMeanwhileIsStillTheOwner() throws Exception {
        String token = tokenOf(admin);

        ResultActions result = sendDuring(
                "update \"user\" set email = '" + newEmail + "' where id = :id",
                admin,
                () -> updateStaff(token, admin, newEmail, NEW_PASSWORD));

        expectError(result, "400", ErrorCode.BAD_REQUEST);
        assertThat(stored(admin).getPassword()).isEqualTo(admin.getPassword());
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void aChangeDoesNotUndoADeactivation(Change change) throws Exception {
        String token = tokenOf(instructor);

        sendDuring(
                "update \"user\" set active = false where id = :id", instructor, () -> send(change, token, PASSWORD));

        assertThat(stored(instructor).isActive()).isFalse();
    }

    @Test
    void onlyOneOfTwoPasswordChangesAtOnceSucceeds() throws Exception {
        String token = tokenOf(instructor);

        List<ResultActions> results = sendDuring(
                "update \"user\" set headline = 'locked' where id = :id",
                instructor,
                List.of(
                        () -> changePassword(token, PASSWORD, "first-secret"),
                        () -> changePassword(token, PASSWORD, "second-secret")));

        assertThat(List.of(data(results.get(0)), data(results.get(1))))
                .containsExactlyInAnyOrder("null", ErrorCode.CURRENT_PASSWORD_INCORRECT.getCode());
    }

    @Test
    void onlyOneOfTwoStaffUsersGetsTheSameEmail() throws Exception {
        String token = tokenOf(instructor);

        ResultActions result = sendDuring(
                "update \"user\" set email = '" + newEmail + "' where id = :id",
                otherStaff,
                () -> changeEmail(token, PASSWORD, newEmail));

        expectError(result, "400", ErrorCode.USER_EMAIL_DUPLICATED);
        assertThat(stored(otherStaff).getEmail()).isEqualTo(newEmail);
        assertThat(stored(instructor).getEmail()).isEqualTo(instructor.getEmail());
    }

    @Test
    void passwordsAreNeitherLoggedNorReturned(CapturedOutput output) throws Exception {
        String token = tokenOf(instructor);

        String responses = content(changePassword(token, WRONG_PASSWORD, NEW_PASSWORD))
                + content(changeEmail(token, WRONG_PASSWORD, newEmail))
                + content(expectNoContent(changePassword(token, PASSWORD, NEW_PASSWORD)))
                + content(expectNoContent(changeEmail(token, NEW_PASSWORD, newEmail)));

        assertThat(responses).doesNotContain(PASSWORD, WRONG_PASSWORD, NEW_PASSWORD);
        assertThat(output.getAll()).doesNotContain(PASSWORD, WRONG_PASSWORD, NEW_PASSWORD);
    }

    private ResultActions changePassword(String token, String currentPassword, String newPassword) throws Exception {
        return putJson(path(Change.PASSWORD), token, """
                        {"current_password": "%s", "new_password": "%s"}""".formatted(currentPassword, newPassword));
    }

    private ResultActions changeEmail(String token, String currentPassword, String email) throws Exception {
        return putJson(path(Change.EMAIL), token, """
                        {"current_password": "%s", "new_email": "%s"}""".formatted(currentPassword, email));
    }

    private ResultActions send(Change change, String token, String currentPassword) throws Exception {
        return putJson(path(change), token, body(change, currentPassword));
    }

    private String body(Change change, String currentPassword) {
        return """
                {"current_password": "%s", "%s": "%s"}""".formatted(currentPassword, newField(change), newValue(change));
    }

    private static String path(Change change) {
        return "/api/v1/admin/users/" + (change == Change.PASSWORD ? "password" : "email");
    }

    private static String newField(Change change) {
        return change == Change.PASSWORD ? "new_password" : "new_email";
    }

    private String newValue(Change change) {
        return change == Change.PASSWORD ? NEW_PASSWORD : newEmail;
    }

    private ResultActions updateStaff(String token, User user, String email, String password) throws Exception {
        String credentials = """
                "email": "%s", "password": "%s", """.formatted(email, password);
        return updateStaff(token, user, credentials, "Changed", "");
    }

    private ResultActions updateStaff(String token, User user, String credentials, String firstName, String photo)
            throws Exception {
        return putJson("/api/v1/admin/users/" + user.getId(), token, """
                        {%s"first_name": "%s", "last_name": "Name", "gender": "FEMALE", "active": true, "photo": "%s",
                         "day": 2, "month": 3, "year": 1991, "role": "%s"}""".formatted(
                        credentials, firstName, photo, user.getRole()));
    }

    private ResultActions putJson(String path, String token, String body) throws Exception {
        return mockMvc.perform(put(path)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .header(SignInSites.HEADER, siteOf(email))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}""".formatted(email, password)));
    }

    private String tokenOf(User user) throws Exception {
        return JsonPath.read(content(login(user.getEmail(), PASSWORD)), "$.data.token");
    }

    private ResultActions sendDuring(String otherChange, User changed, Callable<ResultActions> request)
            throws Exception {
        return sendDuring(otherChange, changed, List.of(request)).getFirst();
    }

    /** Sends the requests while the other change is written but not committed yet. All of them must wait for it. */
    private List<ResultActions> sendDuring(String otherChange, User changed, List<Callable<ResultActions>> requests)
            throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<ResultActions>> responses = transaction.execute(_ -> {
                entityManager
                        .createNativeQuery(otherChange)
                        .setParameter("id", changed.getId())
                        .executeUpdate();
                List<Future<ResultActions>> started =
                        requests.stream().map(executor::submit).toList();
                await().atMost(Duration.ofSeconds(10))
                        .until(() -> started.stream().anyMatch(Future::isDone) || waitingRequests() == requests.size());
                assertThat(started)
                        .as("requests that did not wait for the other change")
                        .noneMatch(Future::isDone);
                return started;
            });
            List<ResultActions> results = new ArrayList<>();
            for (Future<ResultActions> response : responses) {
                results.add(response.get());
            }
            return results;
        }
    }

    private long waitingRequests() {
        return ((Number) entityManager
                        .createNativeQuery("select count(*) from pg_stat_activity where wait_event_type = 'Lock'")
                        .getSingleResult())
                .longValue();
    }

    private ResultActions expectNoContent(ResultActions result) throws Exception {
        return result.andExpect(jsonPath("$.status").value("204"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    private void expectLogin(String email, String password) throws Exception {
        login(email, password).andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    private void expectAccepted(User user, String token) throws Exception {
        updateStaff(token, user, user.getEmail(), "")
                .andExpect(jsonPath("$.status").value("200"));
    }

    private static String content(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private static String data(ResultActions result) throws Exception {
        return String.valueOf((Object) JsonPath.read(content(result), "$.data"));
    }

    private User userWith(ERole role) {
        return role == ERole.ROLE_ADMIN ? admin : instructor;
    }

    private User staff(String email, ERole role) {
        return User.builder()
                .email(email)
                .password(passwordEncoder.encode(PASSWORD))
                .firstName("Original")
                .lastName("Name")
                .headline("Headline")
                .gender(EGender.FEMALE)
                .active(true)
                .photo("original.png")
                .dateOfBirth(LocalDate.of(1991, 3, 2))
                .role(role)
                .build();
    }

    private User stored(User user) {
        return transaction.execute(_ -> entityManager.find(User.class, user.getId()));
    }

    private List<Object> row(User user) {
        return columns("*", user);
    }

    private List<Object> profile(User user) {
        return columns("email, first_name, last_name, headline, gender, active, photo, date_of_birth, role", user);
    }

    private List<Object> columns(String columns, User user) {
        Object[] values = (Object[]) entityManager
                .createNativeQuery("select " + columns + " from \"user\" where id = :id")
                .setParameter("id", user.getId())
                .getSingleResult();
        return Arrays.asList(values);
    }
}
