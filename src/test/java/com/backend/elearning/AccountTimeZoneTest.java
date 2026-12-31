package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

/** The time zone of an account, which is changed with the profile (spec 017, rules 17 to 19). */
class AccountTimeZoneTest extends CourseApiTest {

    private static final String PASSWORD = "current-secret";
    private static final String VIETNAM = "Asia/Ho_Chi_Minh";
    private static final String STUDENT_PROFILE = "/api/v1/students/profile";
    private static final String STAFF = "/api/v1/admin/users/{id}";

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String student;
    private String teacher;
    private String admin;

    /** The student has no last name, like one from GitHub with a name of one word. */
    @BeforeEach
    void createAccounts() {
        String suffix = UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        student = "student-" + suffix;
        teacher = "teacher-" + suffix;
        admin = "admin-" + suffix;
        transaction.executeWithoutResult(_ -> {
            entityManager.persist(Student.builder()
                    .email(student)
                    .password(passwordEncoder.encode(PASSWORD))
                    .firstName("octocat")
                    .lastName("")
                    .active(true)
                    .emailVerified(true)
                    .build());
            entityManager.persist(staff(teacher, ERole.ROLE_INSTRUCTOR));
            entityManager.persist(staff(admin, ERole.ROLE_ADMIN));
        });
    }

    @Test
    void studentWithoutALastNameSavesOnlyTheTimeZone() throws Exception {
        saveAsStudent("\"timezone\": \"Asia/Ho_Chi_Minh\"")
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.timezone").value(VIETNAM))
                .andExpect(jsonPath("$.data.first_name").value("octocat"))
                .andExpect(jsonPath("$.data.last_name").value(""));

        assertThat(findStudent(student).getTimezone()).isEqualTo(VIETNAM);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"gender\": \"MALE\"", "\"timezone\": null, \"first_name\": null, \"last_name\": null"})
    void missingValuesOfAStudentKeepTheSavedOnes(String fields) throws Exception {
        saveAsStudent("\"timezone\": \"Asia/Ho_Chi_Minh\", \"last_name\": \"Nguyen\"");

        saveAsStudent(fields).andExpect(jsonPath("$.status").value("200"));

        Student saved = findStudent(student);
        assertThat(saved.getTimezone()).isEqualTo(VIETNAM);
        assertThat(saved.getFirstName()).isEqualTo("octocat");
        assertThat(saved.getLastName()).isEqualTo("Nguyen");
    }

    @ParameterizedTest
    @ValueSource(strings = {"+07:00", "GMT+7", "SystemV/PST8", "abc", ""})
    void wrongTimeZoneSavesNothing(String timezone) throws Exception {
        expectError(
                saveAsStudent("\"first_name\": \"Changed\", \"timezone\": \"%s\"".formatted(timezone)),
                "400",
                ErrorCode.BAD_REQUEST);
        expectError(saveStaff(teacher, teacher, "\"" + timezone + "\""), "400", ErrorCode.BAD_REQUEST);

        assertThat(findStudent(student).getFirstName()).isEqualTo("octocat");
        assertThat(findStudent(student).getTimezone()).isNull();
        assertThat(findStaff(teacher).getFirstName()).isEqualTo("Original");
        assertThat(findStaff(teacher).getTimezone()).isNull();
    }

    @Test
    void staffSaveTheirOwnTimeZone() throws Exception {
        for (String email : new String[] {teacher, admin}) {
            saveStaff(email, email, "\"Asia/Ho_Chi_Minh\"")
                    .andExpect(jsonPath("$.data.timezone").value(VIETNAM));
            saveStaff(email, email, "null")
                    .andExpect(jsonPath("$.data.timezone").value(VIETNAM));

            assertThat(findStaff(email).getTimezone()).isEqualTo(VIETNAM);
        }
    }

    @Test
    void onlyAnAdminSavesTheTimeZoneOfSomeoneElse() throws Exception {
        expectError(saveStaff(teacher, admin, "\"UTC\""), "403", ErrorCode.UNAUTHORIZED);
        expectError(saveStudentAs(otherStudent, "\"timezone\": \"UTC\""), "403", ErrorCode.UNAUTHORIZED);

        saveStaff(admin, teacher, "\"UTC\"")
                .andExpect(jsonPath("$.data.timezone").value("UTC"));

        assertThat(findStaff(admin).getTimezone()).isNull();
        assertThat(findStudent(student).getTimezone()).isNull();
    }

    @Test
    void theTimeZoneIsInTheAdminDetailButNotInTheProfile() throws Exception {
        Long teacherId = findStaff(teacher).getId();
        saveStaff(teacher, teacher, "\"Asia/Ho_Chi_Minh\"");

        mockMvc.perform(get(STAFF, teacherId).with(asStaff(admin)))
                .andExpect(jsonPath("$.data.email").value(teacher))
                .andExpect(jsonPath("$.data.timezone").value(VIETNAM));
        mockMvc.perform(get("/api/v1/users/{id}", teacherId).with(asStaff(admin)))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.timezone").doesNotExist())
                .andExpect(jsonPath("$.data.user").doesNotExist());
    }

    @Test
    void loginReturnsTheTimeZone() throws Exception {
        login(student).andExpect(jsonPath("$.data.user.timezone").isEmpty());
        saveAsStudent("\"timezone\": \"Asia/Ho_Chi_Minh\"");
        saveStaff(teacher, teacher, "\"America/New_York\"");

        login(student).andExpect(jsonPath("$.data.user.timezone").value(VIETNAM));
        login(teacher).andExpect(jsonPath("$.data.user.timezone").value("America/New_York"));
    }

    private ResultActions login(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .header(SignInSites.HEADER, siteOf(email))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, PASSWORD)))
                .andExpect(jsonPath("$.status").value("200"));
    }

    private ResultActions saveAsStudent(String fields) throws Exception {
        return saveStudentAs(student, fields);
    }

    private ResultActions saveStudentAs(String caller, String fields) throws Exception {
        return mockMvc.perform(put(STUDENT_PROFILE)
                .with(as(caller, "STUDENT"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\": %d, %s}".formatted(findStudent(student).getId(), fields)));
    }

    private ResultActions saveStaff(String caller, String changed, String timezone) throws Exception {
        User user = findStaff(changed);
        return mockMvc.perform(put(STAFF, user.getId())
                .with(asStaff(caller))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "first_name": "Changed", "last_name": "Name", "gender": "FEMALE",
                         "active": true, "day": 2, "month": 3, "year": 1991, "role": "%s", "timezone": %s}
                        """.formatted(changed, user.getRole(), timezone)));
    }

    private User staff(String email, ERole role) {
        return User.builder()
                .email(email)
                .password(passwordEncoder.encode(PASSWORD))
                .firstName("Original")
                .lastName("Name")
                .gender(EGender.FEMALE)
                .active(true)
                .dateOfBirth(LocalDate.of(1991, 3, 2))
                .role(role)
                .build();
    }
}
