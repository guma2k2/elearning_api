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
import com.zaxxer.hikari.HikariDataSource;
import java.time.LocalDate;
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
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The language of an account, which is changed with the profile (spec 017, rules 28 to 33). */
@Import(RedisTestConfig.class)
class AccountLanguageTest extends CourseApiTest {

    private static final Locale VIETNAMESE = Locale.of("vi");
    private static final String PASSWORD = "current-secret-1";
    private static final String STAFF = "/api/v1/admin/users";
    private static final String REGISTER = "/api/v1/auth/register";

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private HikariDataSource dataSource;

    @Autowired
    private LocalContainerEntityManagerFactoryBean entityManagerFactory;

    /** A student and a staff user have this same email. */
    private String shared;

    private String admin;

    @BeforeEach
    void createAccounts() {
        shared = newEmail();
        admin = newEmail();
        transaction.executeWithoutResult(_ -> {
            entityManager.persist(Student.builder()
                    .email(shared)
                    .password(passwordEncoder.encode(PASSWORD))
                    .firstName("An")
                    .lastName("Le")
                    .active(true)
                    .emailVerified(true)
                    .build());
            entityManager.persist(staff(shared, ERole.ROLE_INSTRUCTOR));
            entityManager.persist(staff(admin, ERole.ROLE_ADMIN));
        });
    }

    @ParameterizedTest
    @CsvSource({"'vi-VN,vi;q=0.9,en;q=0.8', vi", "en, en", "fr, en"})
    void aRegistrationSavesTheLanguageOfTheRequest(String header, String expected) throws Exception {
        String email = newEmail();

        register(email, header)
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.user.language").value(expected));

        assertThat(findStudent(email).getLanguage()).isEqualTo(Locale.of(expected));
    }

    @Test
    void registeringAgainKeepsTheLanguageAndTheTimeZone() throws Exception {
        String email = newEmail();
        register(email, "vi");
        jdbcTemplate.update("update student set timezone = 'Asia/Ho_Chi_Minh' where email = ?", email);

        expectError(register(email, "en"), "400", ErrorCode.ACCOUNT_NOT_VERIFIED);

        assertThat(findStudent(email).getLanguage()).isEqualTo(VIETNAMESE);
        assertThat(findStudent(email).getTimezone()).isEqualTo("Asia/Ho_Chi_Minh");
    }

    @Test
    void newStaffGetTheDefaultAndNotTheLanguageOfTheAdmin() throws Exception {
        String email = newEmail();

        send(post(STAFF).header(HttpHeaders.ACCEPT_LANGUAGE, "vi").with(asStaff(admin)), """
                {"email": "%s", "first_name": "Binh", "last_name": "Le", "password": "%s", "gender": "MALE",
                 "active": true, "photo": "", "day": 1, "month": 1, "year": 1990, "role": "ROLE_INSTRUCTOR"}
                """.formatted(email, PASSWORD))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.language").value("en"));

        assertThat(findStaff(email).getLanguage()).isEqualTo(Locale.ENGLISH);
    }

    @Test
    void studentAndStaffWithTheSameEmailHaveTheirOwnLanguage() throws Exception {
        saveAsStudent("\"language\": \"vi\", \"timezone\": \"Asia/Ho_Chi_Minh\"")
                .andExpect(jsonPath("$.data.language").value("vi"));
        assertThat(findStaff(shared).getLanguage()).isEqualTo(Locale.ENGLISH);
        assertThat(findStaff(shared).getTimezone()).isNull();

        saveAsStudent("\"language\": \"en\"")
                .andExpect(jsonPath("$.data.language").value("en"));
        saveAsStaff("\"vi\"").andExpect(jsonPath("$.data.language").value("vi"));
        assertThat(findStudent(shared).getLanguage()).isEqualTo(Locale.ENGLISH);
        assertThat(findStaff(shared).getLanguage()).isEqualTo(VIETNAMESE);
    }

    @Test
    void anAdminChangesTheirOwnLanguage() throws Exception {
        send(put(STAFF + "/{id}", findStaff(admin).getId()).with(asStaff(admin)), """
                {"email": "%s", "first_name": "Admin", "last_name": "Name", "gender": "FEMALE", "active": true,
                 "day": 2, "month": 3, "year": 1991, "role": "ROLE_ADMIN", "language": "vi"}
                """.formatted(admin))
                .andExpect(jsonPath("$.data.language").value("vi"));

        assertThat(findStaff(admin).getLanguage()).isEqualTo(VIETNAMESE);
    }

    @Test
    void aMissingLanguageKeepsTheSavedOne() throws Exception {
        saveAsStudent("\"language\": \"vi\"");
        saveAsStaff("\"vi\"");

        saveAsStudent("\"timezone\": \"UTC\"")
                .andExpect(jsonPath("$.data.language").value("vi"));
        saveAsStudent("\"language\": null")
                .andExpect(jsonPath("$.data.language").value("vi"));
        saveAsStaff("null").andExpect(jsonPath("$.data.language").value("vi"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"fr", "", "VI", "vi-VN"})
    void anUnsupportedLanguageSavesNothing(String language) throws Exception {
        expectError(
                saveAsStudent("\"first_name\": \"Changed\", \"language\": \"%s\"".formatted(language)),
                "400",
                ErrorCode.BAD_REQUEST);
        expectError(saveAsStaff("\"" + language + "\""), "400", ErrorCode.BAD_REQUEST);

        assertThat(findStudent(shared).getFirstName()).isEqualTo("An");
        assertThat(findStudent(shared).getLanguage()).isEqualTo(Locale.ENGLISH);
        assertThat(findStaff(shared).getFirstName()).isEqualTo("Original");
        assertThat(findStaff(shared).getLanguage()).isEqualTo(Locale.ENGLISH);
    }

    @Test
    void aLoginReturnsTheSavedLanguageAndDoesNotChangeIt() throws Exception {
        saveAsStaff("\"vi\"");

        send(
                        post("/api/v1/auth/login")
                                .header(SignInSites.HEADER, siteOf(shared))
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "en"),
                        """
                {"email": "%s", "password": "%s"}""".formatted(shared, PASSWORD))
                .andExpect(jsonPath("$.data.user.role").value("ROLE_INSTRUCTOR"))
                .andExpect(jsonPath("$.data.user.language").value("vi"));

        assertThat(findStaff(shared).getLanguage()).isEqualTo(VIETNAMESE);
    }

    @Test
    void theLanguageIsInTheAdminDetailButNotInTheProfile() throws Exception {
        Long id = findStaff(shared).getId();

        mockMvc.perform(get(STAFF + "/{id}", id).with(asStaff(admin)))
                .andExpect(jsonPath("$.data.language").value("en"));
        mockMvc.perform(get("/api/v1/users/{id}", id).with(asStaff(admin)))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.language").doesNotExist());
    }

    @Test
    void accountsFromBeforeTheDeploymentGetEnglish() {
        for (String table : List.of("student", "\"user\"")) {
            jdbcTemplate.execute("alter table %s drop column language".formatted(table));
        }

        Map<String, Object> update = new HashMap<>(entityManagerFactory.getJpaPropertyMap());
        update.put("hibernate.hbm2ddl.auto", "update");
        entityManagerFactory
                .getPersistenceProvider()
                .generateSchema(entityManagerFactory.getPersistenceUnitInfo(), update);
        // Open connections still have prepared queries with the old column.
        dataSource.getHikariPoolMXBean().softEvictConnections();

        assertThat(findStudent(shared).getLanguage()).isEqualTo(Locale.ENGLISH);
        assertThat(findStaff(shared).getLanguage()).isEqualTo(Locale.ENGLISH);
        assertThat(jdbcTemplate.queryForList("""
                        select is_nullable from information_schema.columns
                        where table_name in ('student', 'user') and column_name = 'language'""", String.class)).containsExactly("NO", "NO");
    }

    private ResultActions register(String email, String language) throws Exception {
        return send(
                post(REGISTER).header(SignInSites.HEADER, STUDENT_SITE).header(HttpHeaders.ACCEPT_LANGUAGE, language),
                """
                {"email": "%s", "first_name": "New", "last_name": "Name", "password": "%s"}""".formatted(email, PASSWORD));
    }

    private ResultActions saveAsStudent(String fields) throws Exception {
        return send(
                put("/api/v1/students/profile").with(as(shared, "STUDENT")),
                "{\"id\": %d, %s}".formatted(findStudent(shared).getId(), fields));
    }

    private ResultActions saveAsStaff(String language) throws Exception {
        return send(
                put(STAFF + "/{id}", findStaff(shared).getId()).with(asStaff(shared)), """
                {"email": "%s", "first_name": "Changed", "last_name": "Name", "gender": "FEMALE",
                 "active": true, "day": 2, "month": 3, "year": 1991, "role": "ROLE_INSTRUCTOR", "language": %s}
                """.formatted(shared, language));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String newEmail() {
        return UUID.randomUUID().toString().substring(0, 13) + "@example.com";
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
