package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.discussion.model.UserAnswer;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.order.model.EOrderStatus;
import com.jayway.jsonpath.JsonPath;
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
import org.junit.jupiter.params.provider.EnumSource;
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
    private static final String STUDENTS = "/api/v1/admin/students";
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
        // The API saves no user without these, but the tests do, and the list needs them.
        jdbcTemplate.update("""
                update "user" set gender = coalesce(gender, 'FEMALE'), date_of_birth = coalesce(date_of_birth, now())""");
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
        for (LocalDate refused : List.of(LocalDate.of(1899, 12, 31), today.plusDays(1))) {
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
    void deletionErrorsAreTranslated() throws Exception {
        Long ownId = findStaff(admin).getId();
        Long ownerId = findStaff(owner).getId();

        asAdmin(delete(USERS + "/{id}", ownId).header(HttpHeaders.ACCEPT_LANGUAGE, "vi"))
                .andExpect(jsonPath("$.data").value(ErrorCode.OWN_ACCOUNT_NOT_ALLOWED.getCode()))
                .andExpect(jsonPath("$.message").value("Bạn không thể vô hiệu hóa hoặc xóa tài khoản của chính mình"));
        asAdmin(delete(USERS + "/{id}", ownerId).header(HttpHeaders.ACCEPT_LANGUAGE, "vi"))
                .andExpect(jsonPath("$.data").value(ErrorCode.USER_IN_USE.getCode()))
                .andExpect(jsonPath("$.message")
                        .value(
                                "Người dùng %d có khóa học hoặc dữ liệu khác nên không thể xóa. Hãy vô hiệu hóa tài khoản"
                                        .formatted(ownerId)));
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

    @Test
    void adminsCannotDeactivateOrDeleteThemselves() throws Exception {
        Long id = findStaff(admin).getId();
        Map<String, Object> before = row(admin);

        for (MockHttpServletRequestBuilder request : List.of(
                put(USERS + "/{id}/status/false", id),
                delete(USERS + "/{id}", id),
                json(put(USERS + "/{id}", id), with(profile(), "active", false)))) {
            expectError(asAdmin(request), "400", ErrorCode.OWN_ACCOUNT_NOT_ALLOWED);
        }

        assertThat(row(admin)).isEqualTo(before);
    }

    @Test
    void adminsCanManageOtherAdmins() throws Exception {
        transaction.executeWithoutResult(_ -> findStaff(otherInstructor).setRole(ERole.ROLE_ADMIN));
        Long id = findStaff(otherInstructor).getId();

        for (boolean active : List.of(false, false, true)) {
            asAdmin(put(USERS + "/{id}/status/{status}", id, active))
                    .andExpect(jsonPath("$.status").value("204"));
            assertThat(row(otherInstructor)).containsEntry("active", active);
        }
        update(otherInstructor, with(profile(), "active", false))
                .andExpect(jsonPath("$.data.active").value(false));
        asAdmin(delete(USERS + "/{id}", id)).andExpect(jsonPath("$.status").value("204"));
        assertThat(countUsersWithId(id)).isZero();
    }

    /** The two tables count their ids separately, so a student can have the id of the admin. */
    @Test
    void aStudentWithTheIdOfTheAdminCanBeDeactivated() throws Exception {
        long id = 500_000;
        jdbcTemplate.update("update \"user\" set id = ? where email = ?", id, admin);
        jdbcTemplate.update("update student set id = ? where email = ?", id, otherStudent);

        asAdmin(put(STUDENTS + "/{id}/status/false", id))
                .andExpect(jsonPath("$.status").value("204"));

        assertThat(jdbcTemplate.queryForObject("select active from student where id = ?", Boolean.class, id))
                .isFalse();
    }

    @Test
    void instructorsCannotDeactivateThemselvesButGetNoError() throws Exception {
        mockMvc.perform(json(put(USERS + "/" + findStaff(owner).getId()), with(profile(), "active", false))
                        .with(asStaff(owner)))
                .andExpect(jsonPath("$.data.first_name").value("Changed"))
                .andExpect(jsonPath("$.data.active").value(true));
    }

    @Test
    void unknownIdsAreErrors() throws Exception {
        for (MockHttpServletRequestBuilder request : List.of(
                get(USERS + "/{id}", UNKNOWN_ID),
                delete(USERS + "/{id}", UNKNOWN_ID),
                put(USERS + "/{id}/status/true", UNKNOWN_ID),
                put(USERS + "/{id}/status/false", UNKNOWN_ID),
                json(put(USERS + "/{id}", UNKNOWN_ID), profile()))) {
            expectError(asAdmin(request), "400", ErrorCode.USER_NOT_FOUND);
        }
        for (boolean active : List.of(true, false)) {
            expectError(
                    asAdmin(put(STUDENTS + "/{id}/status/{status}", UNKNOWN_ID, active)),
                    "400",
                    ErrorCode.STUDENT_NOT_FOUND);
        }
    }

    @Test
    void theUserUpdatedLastIsOnTop() throws Exception {
        update(owner, profile());
        assertThat(emails(USERS)).startsWith(owner);
        update(otherInstructor, profile());
        assertThat(emails(USERS)).startsWith(otherInstructor, owner);

        // A new status is no update.
        asAdmin(put(USERS + "/{id}/status/false", findStaff(owner).getId()));
        assertThat(emails(USERS)).startsWith(otherInstructor, owner);

        jdbcTemplate.update(
                "update \"user\" set updated_at = '2100-01-01' where email in (?, ?)", owner, otherInstructor);
        assertThat(emails(USERS)).startsWith(otherInstructor, owner);
        jdbcTemplate.update("update \"user\" set updated_at = now() where email in (?, ?)", owner, otherInstructor);
    }

    @Test
    void theNewestStudentIsOnTop() throws Exception {
        // The other test classes use the same database, so ids from other tests could be higher.
        jdbcTemplate.update("update student set id = 600001 where email = ?", otherStudent);
        String newest = newStudent();
        jdbcTemplate.update("update student set id = 600002 where email = ?", newest);

        assertThat(emails(STUDENTS)).startsWith(newest, otherStudent);
        String shared = "-" + suffix;
        jdbcTemplate.update("update student set email = 'a' || ? where id = 600001", shared);
        jdbcTemplate.update("update student set email = 'b' || ? where id = 600002", shared);
        assertThat(emails(STUDENTS + "?keyword=" + shared)).containsExactly("b" + shared, "a" + shared);
    }

    @ParameterizedTest
    @ValueSource(strings = {USERS, STUDENTS})
    void pagesHaveFrom1To50Entries(String list) throws Exception {
        for (int pageSize : List.of(1, 50)) {
            asAdmin(get(list + "/paging").param("pageSize", String.valueOf(pageSize)))
                    .andExpect(jsonPath("$.data.page_size").value(pageSize));
        }
        for (String page : List.of("pageSize=0", "pageSize=51", "pageNum=-1")) {
            expectError(asAdmin(get(list + "/paging?" + page)), "400", ErrorCode.BAD_REQUEST);
        }
    }

    private List<String> emails(String list) throws Exception {
        String path = list.contains("?") ? list.replace("?", "/paging?") : list + "/paging";
        return JsonPath.read(
                asAdmin(get(path)).andReturn().getResponse().getContentAsString(), "$.data.content[*].email");
    }

    /** What keeps a user from being deleted. */
    enum UserData {
        COURSE,
        ANSWER,
        EARNING,
        PAYOUT
    }

    @ParameterizedTest
    @EnumSource(UserData.class)
    void aUserWithDataCannotBeDeleted(UserData data) throws Exception {
        save(data, otherInstructor);
        Long id = findStaff(otherInstructor).getId();
        Map<String, Object> before = row(otherInstructor);

        ResultActions deletion = asAdmin(delete(USERS + "/{id}", id));

        expectError(deletion, "400", ErrorCode.USER_IN_USE);
        deletion.andExpect(jsonPath("$.message").value(ErrorCode.USER_IN_USE.format(id)));
        assertThat(row(otherInstructor)).isEqualTo(before);
        jdbcTemplate.update("delete from instructor_earning where instructor_id = ?", id);
        jdbcTemplate.update("delete from payout where instructor_id = ?", id);
    }

    @Test
    void anAdminWhoPaidOthersCanBeDeleted() throws Exception {
        transaction.executeWithoutResult(_ -> findStaff(otherInstructor).setRole(ERole.ROLE_ADMIN));
        Long adminId = findStaff(otherInstructor).getId();
        savePayout(owner, adminId);

        asAdmin(delete(USERS + "/{id}", adminId)).andExpect(jsonPath("$.status").value("204"));

        Long ownerId = findStaff(owner).getId();
        assertThat(jdbcTemplate.queryForObject(
                        "select paid_by from payout where instructor_id = ?", Long.class, ownerId))
                .isEqualTo(adminId);
        jdbcTemplate.update("delete from payout where instructor_id = ?", ownerId);
    }

    @Test
    void aUserWhoGetsACourseDuringTheDeletionIsKept() throws Exception {
        Long id = findStaff(otherInstructor).getId();

        ResultActions deletion = sendWhileLocked(
                () -> save(UserData.COURSE, otherInstructor), () -> asAdmin(delete(USERS + "/{id}", id)));

        expectError(deletion, "400", ErrorCode.USER_IN_USE);
        assertThat(countUsersWithId(id)).isEqualTo(1);
    }

    private void save(UserData data, String email) {
        transaction.executeWithoutResult(_ -> {
            User user = findStaff(email);
            switch (data) {
                case COURSE ->
                    entityManager.persist(Course.builder()
                            .title("Other " + suffix)
                            .slug("other-" + suffix)
                            .status(CourseStatus.UNPUBLISHED)
                            .user(user)
                            .build());
                case ANSWER ->
                    entityManager.persist(
                            UserAnswer.builder().content("Answer").user(user).build());
                case EARNING -> saveEarning(user);
                case PAYOUT -> savePayout(email, findStaff(admin).getId());
            }
        });
    }

    private void saveEarning(User instructor) {
        saveOrderOf(courseId, 1, EOrderStatus.SUCCESS, false);
        entityManager.flush();
        jdbcTemplate.update("""
                insert into instructor_earning (instructor_id, order_detail_id, final_price, percent, amount, earned_at)
                select ?, max(id), 2, 50, 1, now() from order_detail where course_id = ?""", instructor.getId(), courseId);
    }

    private void savePayout(String instructor, Long paidBy) {
        jdbcTemplate.update("""
                insert into payout (instructor_id, month, amount, reference, bank_name, account_number, account_name,
                                    paid_at, paid_by)
                values (?, '2026-12-01', 1, 'FT1', 'TPBank', '0123456', 'NGUYEN VAN A', now(), ?)
                """, findStaff(instructor).getId(), paidBy);
    }

    private long countUsersWithId(Long id) {
        return jdbcTemplate.queryForObject("select count(*) from \"user\" where id = ?", Long.class, id);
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
        return asAdmin(json(request, body));
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(asStaff(admin)));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Map<String, Object> body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body));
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
