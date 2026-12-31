package com.backend.elearning;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.setting.SettingGroup;
import com.backend.elearning.common.setting.SettingStore;
import com.backend.elearning.identity.internal.SignInSites;
import com.backend.elearning.identity.model.AccountLockout;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.PasswordPolicy;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.LocalDate;
import java.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** A student, an instructor and an admin with the same password, on the real database and Redis (spec 008). */
@Import(RedisTestConfig.class)
// Attempts are not counted when Redis is too slow, so a slow first connection must not fail these tests.
@TestPropertySource(properties = "spring.data.redis.timeout=10s")
abstract class LoginSecurityTest extends CourseApiTest {

    protected static final String PASSWORD = "secret-1";
    private static final Long ANY_ADMIN = 1L;

    @MockitoBean
    protected JavaMailSenderImpl mailSender;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected StringRedisTemplate redisTemplate;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    private SettingStore settingStore;

    protected String student;
    protected String staff;
    protected String admin;

    @BeforeEach
    void saveAccounts() {
        redisTemplate.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
        when(mailSender.createMimeMessage()).thenAnswer(_ -> new MimeMessage(Session.getInstance(new Properties())));
        student = otherStudent + "@example.com";
        staff = otherInstructor + "@example.com";
        admin = owner + "@example.com";
        String password = passwordEncoder.encode(PASSWORD);
        transaction.executeWithoutResult(_ -> {
            var savedStudent = findStudent(otherStudent);
            savedStudent.setEmail(student);
            savedStudent.setPassword(password);
            prepareStaff(otherInstructor, staff, ERole.ROLE_INSTRUCTOR, password);
            prepareStaff(owner, admin, ERole.ROLE_ADMIN, password);
        });
    }

    /** Other test classes use the same database. */
    @AfterEach
    void deleteSettings() {
        jdbcTemplate.update("delete from setting");
    }

    private void prepareStaff(String oldEmail, String email, ERole role, String password) {
        User user = entityManager
                .createQuery("select u from User u where u.email = :email", User.class)
                .setParameter("email", oldEmail)
                .getSingleResult();
        user.setEmail(email);
        user.setPassword(password);
        user.setRole(role);
        user.setGender(EGender.FEMALE);
        user.setDateOfBirth(LocalDate.EPOCH);
    }

    protected void savePolicy(PasswordPolicy policy) {
        settingStore.save(SettingGroup.PASSWORD_POLICY, policy, ANY_ADMIN);
    }

    protected void saveLockout(AccountLockout lockout) {
        settingStore.save(SettingGroup.ACCOUNT_LOCKOUT, lockout, ANY_ADMIN);
    }

    protected Long staffId(String email) {
        return jdbcTemplate.queryForObject("select id from \"user\" where email = ?", Long.class, email);
    }

    protected Long studentId(String email) {
        return jdbcTemplate.queryForObject("select id from student where email = ?", Long.class, email);
    }

    protected ResultActions login(String email, String password) throws Exception {
        return loginOn(siteOf(email), email, password);
    }

    protected ResultActions loginOn(String site, String email, String password) throws Exception {
        return send(post("/api/v1/auth/login").header(SignInSites.HEADER, site), """
                {"email": "%s", "password": "%s"}""".formatted(email, password));
    }

    protected String tokenOf(String email) throws Exception {
        return JsonPath.read(content(expectLoggedIn(login(email, PASSWORD))), "$.data.token");
    }

    protected ResultActions expectLoggedIn(ResultActions login) throws Exception {
        return login.andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    protected ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected ResultActions sendAs(String token, MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.header("Authorization", "Bearer " + token), body);
    }

    protected static String content(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}
