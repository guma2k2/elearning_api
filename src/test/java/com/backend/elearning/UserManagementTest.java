package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** Admins manage staff and student accounts (spec 018, part A). */
class UserManagementTest extends CourseApiTest {

    private static final String USERS = "/api/v1/admin/users";
    private static final JsonMapper JSON = new JsonMapper();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String suffix;
    private String admin;

    @BeforeEach
    void saveAdmin() {
        suffix = UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        admin = "admin-" + suffix;
        transaction.executeWithoutResult(_ -> entityManager.persist(User.builder()
                .email(admin)
                .firstName("Ad")
                .lastName("Min")
                .active(true)
                .role(ERole.ROLE_ADMIN)
                .build()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_ADMIN", "ROLE_STUDENT", "abc"})
    void aRoleInAnUpdateIsIgnored(String role) throws Exception {
        for (String updated : List.of(owner, admin)) {
            String saved = findStaff(updated).getRole().name();

            update(updated, with(profile(), "role", role))
                    .andExpect(jsonPath("$.data.first_name").value("Changed"))
                    .andExpect(jsonPath("$.data.role").value(saved));

            assertThat(row(updated)).containsEntry("first_name", "Changed").containsEntry("role", saved);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_ADMIN", "ROLE_INSTRUCTOR"})
    void theRoleIsChosenOnCreation(String role) throws Exception {
        create(with(newUser(), "role", role))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.role").value(role));
    }

    @ParameterizedTest
    @CsvSource(
            nullValues = "null",
            value = {
                "email, null",
                "email, ''",
                "email, no-email",
                "role, null",
                "role, ROLE_STUDENT",
                "first_name, null",
                "first_name, ' '",
                "last_name, null",
                "last_name, ' '",
                "gender, null",
                "day, null",
                "month, 13",
                "year, 1899",
                "year, 999999999",
                "year, -1"
            })
    void invalidDataIsRefusedOnCreation(String field, String value) throws Exception {
        expectNothingCreated(with(newUser(), field, value), ErrorCode.BAD_REQUEST);
    }

    @ParameterizedTest
    @CsvSource(
            nullValues = "null",
            value = {
                "email, ''",
                "email, ' '",
                "email, no-email",
                "first_name, null",
                "first_name, ' '",
                "last_name, null",
                "last_name, ' '",
                "gender, null",
                "day, null",
                "month, 13",
                "year, 1899",
                "year, 999999999",
                "year, -1"
            })
    void invalidDataIsRefusedOnUpdate(String field, String value) throws Exception {
        expectNothingUpdated(with(profile(), field, value), ErrorCode.BAD_REQUEST);
    }

    @ParameterizedTest
    @CsvSource({"first_name, 20", "last_name, 20", "photo, 255", "email, 50"})
    void theLongestValueIsSavedAndALongerOneIsRefused(String field, int maxLength) throws Exception {
        String longest =
                field.equals("email") ? "a".repeat(maxLength - suffix.length()) + suffix : "a".repeat(maxLength);

        expectNothingCreated(with(newUser(), field, "a" + longest), ErrorCode.BAD_REQUEST);
        expectNothingUpdated(with(profile(), field, "a" + longest), ErrorCode.BAD_REQUEST);

        create(with(newUser(), field, longest)).andExpect(jsonPath("$.status").value("200"));
        update(otherInstructor, with(profile(), field, field.equals("email") ? "b" + longest.substring(1) : longest))
                .andExpect(jsonPath("$.status").value("200"));
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from \"user\" where length(" + field + ") = ? and " + field + " like ?",
                        Integer.class,
                        maxLength,
                        "%" + longest.substring(1)))
                .isGreaterThanOrEqualTo(2);
    }

    @Test
    void birthDatesAreFrom1900UntilToday() throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        for (LocalDate allowed : List.of(LocalDate.of(1900, 1, 1), today)) {
            create(born(newUser(), allowed))
                    .andExpect(jsonPath("$.data.date_of_birth").value(allowed.toString()));
            update(owner, born(profile(), allowed))
                    .andExpect(jsonPath("$.data.date_of_birth").value(allowed.toString()));
        }
        // Two days, so the test also passes when it runs around midnight.
        for (LocalDate refused : List.of(LocalDate.of(1899, 12, 31), today.plusDays(2))) {
            expectNothingCreated(born(newUser(), refused), ErrorCode.BAD_REQUEST);
            expectNothingUpdated(born(profile(), refused), ErrorCode.BAD_REQUEST);
        }
        Map<String, Object> february30 = with(with(profile(), "day", 30), "month", 2);
        expectNothingUpdated(february30, ErrorCode.BAD_REQUEST);
    }

    @Test
    void aValueOutsideTheEnumKeepsItsOwnError() throws Exception {
        expectNothingCreated(with(newUser(), "gender", "abc"), ErrorCode.INVALID_ENUM_VALUE);
        expectNothingCreated(with(newUser(), "role", "abc"), ErrorCode.INVALID_ENUM_VALUE);
        expectNothingUpdated(with(profile(), "gender", "abc"), ErrorCode.INVALID_ENUM_VALUE);
    }

    @Test
    void validationErrorsAreTranslated() throws Exception {
        send(post(USERS).header(HttpHeaders.ACCEPT_LANGUAGE, "vi"), with(newUser(), "gender", null))
                .andExpect(jsonPath("$.message").value("gender không được để trống"));
    }

    @Test
    void anEmailIsUsedOnlyOnceIgnoringCase() throws Exception {
        String student = "Pupil-" + suffix;
        String staff = "Staff-" + suffix;
        transaction.executeWithoutResult(_ -> {
            findStudent(enrolledStudent).setEmail(student);
            findStaff(otherInstructor).setEmail(staff);
        });

        for (String taken : List.of(student, student.toUpperCase(Locale.ROOT), staff, staff.toUpperCase(Locale.ROOT))) {
            expectNothingCreated(with(newUser(), "email", taken), ErrorCode.USER_EMAIL_DUPLICATED);
            expectNothingUpdated(with(profile(), "email", taken), ErrorCode.USER_EMAIL_DUPLICATED);
        }
        String unused = "New-" + suffix;
        update(owner, with(profile(), "email", unused))
                .andExpect(jsonPath("$.data.email").value(unused));
        // The own email does not count as taken.
        update(unused, with(profile(), "email", unused.toLowerCase(Locale.ROOT)))
                .andExpect(jsonPath("$.data.email").value(unused.toLowerCase(Locale.ROOT)));
    }

    @Test
    void anUpdateWithoutAnEmailKeepsIt() throws Exception {
        for (Map<String, Object> body : List.of(profile(), with(profile(), "email", null))) {
            update(owner, body).andExpect(jsonPath("$.data.email").value(owner));
        }
    }

    @Test
    void anAccountWithADuplicateEmailCanStillChangeItsOtherFields() throws Exception {
        String duplicate = "Twice-" + suffix;
        transaction.executeWithoutResult(_ -> {
            findStaff(owner).setEmail(duplicate);
            findStaff(otherInstructor).setEmail(duplicate.toLowerCase(Locale.ROOT));
        });

        update(duplicate, with(profile(), "email", duplicate))
                .andExpect(jsonPath("$.data.first_name").value("Changed"));
    }

    @Test
    void onlyOneOfTwoRequestsAtOnceGetsTheEmail() throws Exception {
        String created = "created-" + suffix;
        String updated = "updated-" + suffix;

        expectError(
                sendWhileLocked(
                        () -> findStaff(otherInstructor).setEmail(created),
                        () -> create(with(newUser(), "email", created))),
                "400",
                ErrorCode.USER_EMAIL_DUPLICATED);
        Long ownerId = findStaff(owner).getId();
        expectError(
                sendWhileLocked(
                        () -> findStaff(created).setEmail(updated),
                        () -> send(put(USERS + "/" + ownerId), with(profile(), "email", updated))),
                "400",
                ErrorCode.USER_EMAIL_DUPLICATED);
    }

    private void expectNothingCreated(Map<String, Object> body, ErrorCode expected) throws Exception {
        long before = countUsers();
        expectError(create(body), "400", expected);
        assertThat(countUsers()).isEqualTo(before);
    }

    private void expectNothingUpdated(Map<String, Object> body, ErrorCode expected) throws Exception {
        Map<String, Object> before = row(owner);
        expectError(update(owner, body), "400", expected);
        assertThat(row(owner)).isEqualTo(before);
    }

    private ResultActions create(Map<String, Object> body) throws Exception {
        return send(post(USERS), body);
    }

    private ResultActions update(String email, Map<String, Object> body) throws Exception {
        return send(put(USERS + "/" + findStaff(email).getId()), body);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Map<String, Object> body) throws Exception {
        return mockMvc.perform(request.with(asStaff(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)));
    }

    private Map<String, Object> newUser() {
        Map<String, Object> body = with(profile(), "email", "new-" + UUID.randomUUID() + "@a.com");
        body.put("password", "secret-1");
        body.put("role", "ROLE_INSTRUCTOR");
        return body;
    }

    /** A valid update that keeps the email. */
    private static Map<String, Object> profile() {
        return new HashMap<>(Map.of(
                "first_name",
                "Changed",
                "last_name",
                "Name",
                "gender",
                "FEMALE",
                "active",
                true,
                "day",
                2,
                "month",
                3,
                "year",
                1991));
    }

    private static Map<String, Object> born(Map<String, Object> body, LocalDate date) {
        body.putAll(Map.of("day", date.getDayOfMonth(), "month", date.getMonthValue(), "year", date.getYear()));
        return body;
    }

    private static Map<String, Object> with(Map<String, Object> body, String field, Object value) {
        body.put(field, value);
        return body;
    }

    private long countUsers() {
        return jdbcTemplate.queryForObject("select count(*) from \"user\"", Long.class);
    }

    private Map<String, Object> row(String email) {
        return jdbcTemplate.queryForMap("select * from \"user\" where email = ?", email);
    }
}
