package com.backend.elearning.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.backend.elearning.TestConfig;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.identity.internal.LoginSessionRepository;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.internal.oauth.OauthClient;
import com.backend.elearning.identity.internal.oauth.OauthUserInfo;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.LoginSession;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.OutboundAuthenticationVM;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@DataJpaTest
@Import({TestConfig.class, LoginSessionService.class, JWTUtil.class})
@TestPropertySource(properties = "jwt.secret=test-secret-test-secret-test-secret-test-secret")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class LoginSessionServiceTest {

    private static final ClientDevice DEVICE = new ClientDevice("Browser", "203.0.113.7");

    @Autowired
    private LoginSessionService loginSessionService;

    @Autowired
    private LoginSessionRepository loginSessionRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JWTUtil jwtUtil;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    private Student student;
    private User staff;

    @BeforeEach
    void saveAccounts() {
        student = studentRepository.save(Student.builder()
                .email("student@example.com")
                .password("hash")
                .active(true)
                .emailVerified(true)
                .build());
        staff = userRepository.save(User.builder()
                .email("staff@example.com")
                .password("hash")
                .active(true)
                .role(ERole.ROLE_INSTRUCTOR)
                .build());
    }

    @AfterEach
    void cleanUp() {
        executor.shutdownNow();
        loginSessionRepository.deleteAll();
        studentRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void storesTheDeviceAndExpiresWithTheToken() {
        Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);

        LoginSession session = stored(loginSessionService.openWithPassword(student, DEVICE));

        assertThat(session.getUserAgent()).isEqualTo(DEVICE.userAgent());
        assertThat(session.getIpAddress()).isEqualTo(DEVICE.ipAddress());
        assertThat(session.getRevokedAt()).isNull();
        assertThat(session.getExpiresAt())
                .isBetween(start.plus(15, ChronoUnit.DAYS), Instant.now().plus(15, ChronoUnit.DAYS));
    }

    @Test
    void cutsALongUserAgentAndAcceptsAMissingOne() {
        String cut = loginSessionService.openWithPassword(staff, new ClientDevice("x".repeat(300), "::1"));
        String missing = loginSessionService.openWithPassword(staff, new ClientDevice(null, "::1"));

        assertThat(stored(cut).getUserAgent()).isEqualTo("x".repeat(255));
        assertThat(stored(missing).getUserAgent()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"true, true", "false, false"})
    void databaseRejectsASessionWithoutExactlyOneAccount(boolean withStudent, boolean withStaff) {
        LoginSession session = LoginSession.builder()
                .student(withStudent ? student : null)
                .user(withStaff ? staff : null)
                .ipAddress("::1")
                .lastSeenAt(Instant.now())
                .expiresAt(Instant.now())
                .build();

        assertThatThrownBy(() -> loginSessionRepository.save(session))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void worksOnlyForItsOwnAccount() {
        UUID studentSession = sessionId(loginSessionService.openWithPassword(student, DEVICE));
        UUID staffSession = sessionId(loginSessionService.openWithPassword(staff, DEVICE));
        // The same numeric id and email as the other kind of account.
        User staffTwin =
                User.builder().id(student.getId()).email(student.getEmail()).build();
        Student studentTwin =
                Student.builder().id(staff.getId()).email(staff.getEmail()).build();

        assertThat(loginSessionService.use(studentSession, student)).isTrue();
        assertThat(loginSessionService.use(staffSession, staff)).isTrue();
        assertThat(loginSessionService.use(studentSession, staffTwin)).isFalse();
        assertThat(loginSessionService.use(staffSession, studentTwin)).isFalse();
        assertThat(loginSessionService.use(UUID.randomUUID(), student)).isFalse();
    }

    @Test
    void stopsWorkingOnceEndedOrExpired() {
        UUID ended = sessionId(loginSessionService.openWithPassword(student, DEVICE));
        UUID expired = sessionId(loginSessionService.openWithPassword(student, DEVICE));
        loginSessionService.end(ended);
        jdbcTemplate.update("update session set expires_at = now() where id = ?", expired);

        assertThat(loginSessionService.use(ended, student)).isFalse();
        assertThat(loginSessionService.use(expired, student)).isFalse();
    }

    @Test
    void updatesTheLastUseAtMostOnceInFiveMinutes() {
        UUID id = sessionId(loginSessionService.openWithPassword(student, DEVICE));
        jdbcTemplate.update("update session set last_seen_at = now() - interval '6 minutes' where id = ?", id);

        loginSessionService.use(id, student);
        Instant firstUse = lastSeen(id);
        loginSessionService.use(id, student);

        assertThat(firstUse).isAfter(Instant.now().minus(1, ChronoUnit.MINUTES));
        assertThat(lastSeen(id)).isEqualTo(firstUse);
    }

    @Test
    void cleanUpDeletesOnlyExpiredSessions() {
        UUID active = sessionId(loginSessionService.openWithPassword(student, DEVICE));
        UUID revoked = sessionId(loginSessionService.openWithPassword(student, DEVICE));
        UUID expired = sessionId(loginSessionService.openWithPassword(staff, DEVICE));
        loginSessionService.end(revoked);
        jdbcTemplate.update("update session set expires_at = now() where id = ?", expired);

        loginSessionService.deleteExpired();

        assertThat(loginSessionRepository.findAll())
                .extracting(LoginSession::getId)
                .containsExactlyInAnyOrder(active, revoked);
    }

    @ParameterizedTest
    @CsvSource({
        "password = 'new hash', AUTH_ERROR",
        "email = 'new@example.com', AUTH_ERROR",
        "active = false, ACCOUNT_DISABLED"
    })
    void passwordLoginFailsWhenTheAccountChangesAtTheSameTime(String change, ErrorCode expected) {
        assertFails(
                openDuring("update student set " + change, () -> loginSessionService.openWithPassword(student, DEVICE)),
                expected);
        assertFails(
                openDuring("update \"user\" set " + change, () -> loginSessionService.openWithPassword(staff, DEVICE)),
                expected);
        assertThat(loginSessionRepository.count()).isZero();
    }

    @Test
    void providerLoginSucceedsWhenTheWelcomePasswordIsGeneratedAtTheSameTime() throws Exception {
        Future<?> login = openDuring(
                "update student set password = 'generated'",
                () -> loginSessionService.openWithProvider(student, DEVICE));

        login.get(10, TimeUnit.SECONDS);
        assertThat(loginSessionRepository.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(OauthProvider.class)
    void socialLoginOpensOneSessionThatWorks(OauthProvider provider) {
        OauthClient client = mock();
        when(client.provider()).thenReturn(provider);
        when(client.fetchUser("code")).thenReturn(new OauthUserInfo(student.getEmail(), true, "A", "B", null));
        SocialLoginService socialLoginService = new SocialLoginService(
                List.of(client), userRepository, studentRepository, mock(), loginSessionService, mock());

        String token = socialLoginService
                .authenticate(
                        new OutboundAuthenticationVM("code", "state", provider.name()),
                        "state",
                        ERole.ROLE_STUDENT,
                        DEVICE,
                        Locale.ENGLISH)
                .token();

        assertThat(loginSessionRepository.count()).isEqualTo(1);
        assertThat(loginSessionService.use(sessionId(token), student)).isTrue();
    }

    /** Starts the login while the other change is written but not committed yet. */
    private Future<?> openDuring(String change, Runnable login) {
        return new TransactionTemplate(transactionManager).execute(_ -> {
            jdbcTemplate.update(change);
            Future<?> result = executor.submit(login);
            await().atMost(Duration.ofSeconds(10))
                    .until(() -> jdbcTemplate.queryForObject(
                                    "select count(*) from pg_stat_activity where wait_event_type = 'Lock'",
                                    Integer.class)
                            == 1);
            return result;
        });
    }

    private void assertFails(Future<?> login, ErrorCode expected) {
        assertThatThrownBy(() -> login.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .cause()
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
    }

    private UUID sessionId(String token) {
        return jwtUtil.getSessionId(token);
    }

    private LoginSession stored(String token) {
        return loginSessionRepository.findById(sessionId(token)).orElseThrow();
    }

    private Instant lastSeen(UUID id) {
        return loginSessionRepository.findById(id).orElseThrow().getLastSeenAt();
    }
}
