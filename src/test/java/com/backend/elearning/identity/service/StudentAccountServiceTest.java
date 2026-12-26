package com.backend.elearning.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.RedisTestConfig;
import com.backend.elearning.TestConfig;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.security.JWTAuthenticationFilter;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.identity.api.EmailChangeRequestedEvent;
import com.backend.elearning.identity.internal.EmailChangeStore;
import com.backend.elearning.identity.internal.LoginSessionRepository;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserDetailsServiceImpl;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.internal.VerificationCodeIssuer;
import com.backend.elearning.identity.internal.VerificationCodeStore;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.EmailChangeCodes;
import com.backend.elearning.identity.model.EmailChangeConfirmVM;
import com.backend.elearning.identity.model.EmailChangeRequestVM;
import com.backend.elearning.identity.model.PasswordChangeVM;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.HandlerExceptionResolver;

@DataJpaTest
@ImportAutoConfiguration(DataRedisAutoConfiguration.class)
@Import({
    TestConfig.class,
    RedisTestConfig.class,
    StudentAccountService.class,
    StudentCredentialService.class,
    EmailChangeService.class,
    VerificationCodeIssuer.class,
    VerificationCodeStore.class,
    EmailChangeStore.class,
    UserDetailsServiceImpl.class,
    LoginSessionService.class,
    JWTUtil.class
})
@TestPropertySource(properties = "jwt.secret=test-secret-test-secret-test-secret-test-secret")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@RecordApplicationEvents
class StudentAccountServiceTest {

    private static final String EMAIL = "current@example.com";
    private static final String NEW_EMAIL = "new@example.com";
    private static final String PASSWORD = "secret-1";
    private static final String NEW_PASSWORD = "secret-2";
    private static final ClientDevice DEVICE = new ClientDevice("Browser", "203.0.113.7");

    @MockitoBean
    private RateLimiter rateLimiter;

    @MockitoBean
    private PasswordPolicyService passwordPolicyService;

    @MockitoBean
    private LoginLockService loginLockService;

    @MockitoBean
    private HandlerExceptionResolver handlerExceptionResolver;

    @Autowired
    private StudentAccountService studentAccountService;

    @Autowired
    private StudentCredentialService studentCredentialService;

    @Autowired
    private EmailChangeService emailChangeService;

    @Autowired
    private VerificationCodeIssuer verificationCodeIssuer;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailChangeStore emailChangeStore;

    @Autowired
    private VerificationCodeStore verificationCodeStore;

    @Autowired
    private UserDetailsService userDetailsService;

    @Autowired
    private JWTUtil jwtUtil;

    @Autowired
    private LoginSessionService loginSessionService;

    @Autowired
    private LoginSessionRepository loginSessionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ApplicationEvents events;

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    private Student student;
    private String oldToken;

    @BeforeEach
    void logIn() {
        when(passwordPolicyService.generate()).thenReturn("generated-secret");
        student = saveStudent(EMAIL);
        oldToken = loginSessionService.openWithPassword(student, DEVICE);
        logInAs(EMAIL);
    }

    @AfterEach
    void cleanUp() {
        executor.shutdownNow();
        SecurityContextHolder.clearContext();
        loginSessionRepository.deleteAll();
        studentRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void passwordChangeEndsOldLoginsAndReturnsANewToken() throws Exception {
        Student other = saveStudent("other@example.com");
        String otherToken = loginSessionService.openWithPassword(other, DEVICE);

        String newToken = studentAccountService
                .changePassword(new PasswordChangeVM(PASSWORD, NEW_PASSWORD), DEVICE)
                .token();

        assertThat(passwordEncoder.matches(NEW_PASSWORD, stored().getPassword()))
                .isTrue();
        assertThat(isAccepted(oldToken)).isFalse();
        assertThat(isAccepted(newToken)).isTrue();
        assertThat(isAccepted(otherToken)).isTrue();
        assertThat(studentRepository.findById(other.getId()).orElseThrow().getPassword())
                .isEqualTo(other.getPassword());
        verify(rateLimiter).consume(RateLimitRule.STUDENT_PASSWORD_CHANGE, EMAIL);
        verify(rateLimiter).reset(RateLimitRule.STUDENT_PASSWORD_CHANGE, EMAIL);
    }

    @Test
    void wrongCurrentPasswordChangesNothing() throws Exception {
        assertFails(
                () -> studentAccountService.changePassword(new PasswordChangeVM("wrong", NEW_PASSWORD), DEVICE),
                ErrorCode.CURRENT_PASSWORD_INCORRECT);

        assertThat(stored().getPassword()).isEqualTo(student.getPassword());
        assertThat(isAccepted(oldToken)).isTrue();
        verify(rateLimiter, never()).reset(any(), anyString());
    }

    @Test
    void tooManyAttemptsAreRejectedEvenWithTheRightPassword() {
        doThrow(new ApplicationException(ErrorCode.TOO_MANY_REQUESTS, 60))
                .when(rateLimiter)
                .consume(RateLimitRule.STUDENT_PASSWORD_CHANGE, EMAIL);

        assertFails(
                () -> studentAccountService.changePassword(new PasswordChangeVM(PASSWORD, NEW_PASSWORD), DEVICE),
                ErrorCode.TOO_MANY_REQUESTS);

        assertThat(stored().getPassword()).isEqualTo(student.getPassword());
    }

    @Test
    void passwordResetEndsOldLogins() throws Exception {
        studentCredentialService.resetPassword(EMAIL, NEW_PASSWORD);

        assertThat(passwordEncoder.matches(NEW_PASSWORD, stored().getPassword()))
                .isTrue();
        assertThat(isAccepted(oldToken)).isFalse();
    }

    @Test
    void generatedPasswordKeepsTheStudentLoggedInAndCanBeChanged() throws Exception {
        String generated =
                studentCredentialService.generatePassword(student.getId()).value();

        assertThat(isAccepted(oldToken)).isTrue();
        studentAccountService.changePassword(new PasswordChangeVM(generated, NEW_PASSWORD), DEVICE);
        assertThat(passwordEncoder.matches(NEW_PASSWORD, stored().getPassword()))
                .isTrue();
    }

    @Test
    void emailChangeRequestOnlySendsTwoDifferentCodes() throws Exception {
        requestEmailChange(NEW_EMAIL);

        EmailChangeCodes codes = codes();
        assertThat(codes.currentAddress().email()).isEqualTo(EMAIL);
        assertThat(codes.newAddress().email()).isEqualTo(NEW_EMAIL);
        assertThat(codes.currentAddress().value())
                .isNotEqualTo(codes.newAddress().value());
        assertThat(events.stream(EmailChangeRequestedEvent.class))
                .containsExactly(new EmailChangeRequestedEvent(student.getId()));
        assertThat(stored().getEmail()).isEqualTo(EMAIL);
        assertThat(verificationCodeStore.find(student.getId())).isEmpty();
        assertThat(isAccepted(oldToken)).isTrue();
        verify(rateLimiter).consume(RateLimitRule.STUDENT_EMAIL_CHANGE_REQUEST, EMAIL);
    }

    @Test
    void bothCodesChangeTheEmailAndEndOldLogins() throws Exception {
        requestEmailChange(NEW_EMAIL);

        String newToken = confirm(codes());

        assertThat(stored().getEmail()).isEqualTo(NEW_EMAIL);
        assertThat(isAccepted(oldToken)).isFalse();
        assertThat(isAccepted(newToken)).isTrue();
        verify(rateLimiter).consume(RateLimitRule.STUDENT_EMAIL_CHANGE_CONFIRM, EMAIL);
    }

    @Test
    void oldTokenStaysInvalid_whenSomeoneElseRegistersTheOldEmail() throws Exception {
        requestEmailChange(NEW_EMAIL);
        confirm(codes());
        saveStudent(EMAIL);

        assertThat(isAccepted(oldToken)).isFalse();
    }

    @Test
    void changeOfLetterCaseIsANewEmail() {
        requestEmailChange("Current@example.com");
        confirm(codes());

        assertThat(stored().getEmail()).isEqualTo("Current@example.com");
    }

    @Test
    void unchangedEmailIsRejected() {
        assertFails(() -> requestEmailChange(EMAIL), ErrorCode.BAD_REQUEST);
    }

    @Test
    void eitherWrongCodeIsRejected() throws Exception {
        requestEmailChange(NEW_EMAIL);
        String currentCode = codes().currentAddress().value();
        String newCode = codes().newAddress().value();

        assertConfirmFails("000000", newCode, ErrorCode.INVALID_CODE);
        assertConfirmFails(currentCode, "000000", ErrorCode.INVALID_CODE);
        assertConfirmFails(newCode, currentCode, ErrorCode.INVALID_CODE);

        assertThat(stored().getEmail()).isEqualTo(EMAIL);
        assertThat(isAccepted(oldToken)).isTrue();
    }

    @Test
    void expiredCodesAreRejected() {
        requestEmailChange(NEW_EMAIL);
        EmailChangeCodes codes = codes();
        // Redis removes the codes once they expire.
        emailChangeStore.delete(student.getId());

        assertConfirmFails(codes, ErrorCode.INVALID_CODE);
        assertThat(stored().getEmail()).isEqualTo(EMAIL);
    }

    @Test
    void usedReplacedAndForeignCodesAreRejected() {
        requestEmailChange("first@example.com");
        EmailChangeCodes replaced = codes();
        requestEmailChange(NEW_EMAIL);
        EmailChangeCodes current = codes();
        assertConfirmFails(replaced, ErrorCode.INVALID_CODE);

        saveStudent("other@example.com");
        logInAs("other@example.com");
        assertConfirmFails(current, ErrorCode.INVALID_CODE);

        logInAs(EMAIL);
        confirm(current);
        logInAs(NEW_EMAIL);
        assertConfirmFails(current, ErrorCode.INVALID_CODE);
    }

    @Test
    void accountVerificationCodeCannotConfirmAnEmailChange() {
        verificationCodeIssuer.issue(student);
        String accountCode = verificationCodeStore.find(student.getId()).orElseThrow();
        requestEmailChange(NEW_EMAIL);

        assertThat(verificationCodeStore.find(student.getId())).contains(accountCode);
        assertConfirmFails(accountCode, accountCode, ErrorCode.INVALID_CODE);
    }

    @Test
    void emailOfAnotherAccountIsRejectedOnRequest() {
        saveStudent("student@example.com");
        saveStaff("staff@example.com");

        assertFails(() -> requestEmailChange("student@example.com"), ErrorCode.USER_EMAIL_DUPLICATED);
        assertFails(() -> requestEmailChange("staff@example.com"), ErrorCode.USER_EMAIL_DUPLICATED);
    }

    @Test
    void emailTakenSinceTheRequestIsRejectedOnConfirm() throws Exception {
        requestEmailChange(NEW_EMAIL);
        saveStaff(NEW_EMAIL);

        assertConfirmFails(codes(), ErrorCode.USER_EMAIL_DUPLICATED);
        assertThat(emailChangeService.findCodes(student.getId())).isPresent();
        assertThat(stored().getEmail()).isEqualTo(EMAIL);
        assertThat(isAccepted(oldToken)).isTrue();
    }

    @Test
    void onlyOneStudentGetsAnEmailConfirmedTwiceAtOnce() {
        Student other = saveStudent("other@example.com");
        requestEmailChange(NEW_EMAIL);
        EmailChangeCodes codes = codes();

        Future<?> confirmation =
                runDuring("update student set email = '" + NEW_EMAIL + "' where id = " + other.getId(), () -> {
                    logInAs(EMAIL);
                    confirm(codes);
                });

        assertThatThrownBy(() -> confirmation.get(10, TimeUnit.SECONDS))
                .cause()
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.USER_EMAIL_DUPLICATED));
        assertThat(stored().getEmail()).isEqualTo(EMAIL);
    }

    @Test
    void sendingACodeDoesNotWriteAnExistingStudent() {
        jdbcTemplate.update("update student set email = ?", NEW_EMAIL);

        verificationCodeIssuer.issue(student);

        assertThat(verificationCodeStore.find(student.getId())).isPresent();
        assertThat(stored().getEmail()).isEqualTo(NEW_EMAIL);
    }

    @Test
    void verifyingACodeKeepsAnEmailAndPasswordSavedAtTheSameTime() throws Exception {
        jdbcTemplate.update("update student set active = false, email_verified = false");

        assertKeepsOverlappingChange(() -> studentRepository.activate(student.getId()));

        assertThat(stored().isActive()).isTrue();
        assertThat(stored().isEmailVerified()).isTrue();
    }

    @Test
    void verifyingACodeKeepsADeactivationSavedAtTheSameTime() throws Exception {
        jdbcTemplate.update("update student set active = false, email_verified = false");

        runDuring("update student set email_verified = true", () -> studentRepository.activate(student.getId()))
                .get(10, TimeUnit.SECONDS);

        assertThat(stored().isActive()).isFalse();
    }

    /** The login checked the old password just before it was changed. */
    @Test
    void loginWithTheOldPasswordFails_whenThePasswordChangesAtTheSameTime() {
        Future<?> login = new TransactionTemplate(transactionManager).execute(_ -> {
            studentCredentialService.changePassword(EMAIL, PASSWORD, NEW_PASSWORD, DEVICE);
            Future<?> result = executor.submit(() -> loginSessionService.openWithPassword(student, DEVICE));
            awaitALockedQuery();
            return result;
        });

        assertThatThrownBy(() -> login.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(ApplicationException.class);
        assertThat(jdbcTemplate.queryForObject("select count(*) from session where revoked_at is null", Integer.class))
                .as("only the session returned by the password change")
                .isEqualTo(1);
    }

    /** The login is saved first, so the password change has to end it. */
    @Test
    void passwordChangeEndsALoginSavedAtTheSameTime() throws Exception {
        AtomicReference<String> loginToken = new AtomicReference<>();
        Future<?> change = new TransactionTemplate(transactionManager).execute(_ -> {
            loginToken.set(loginSessionService.openWithPassword(student, DEVICE));
            Future<?> result = executor.submit(
                    () -> studentCredentialService.changePassword(EMAIL, PASSWORD, NEW_PASSWORD, DEVICE));
            awaitALockedQuery();
            return result;
        });

        change.get(10, TimeUnit.SECONDS);
        assertThat(isAccepted(loginToken.get())).isFalse();
    }

    @Test
    void failedSessionChangeKeepsTheOldPasswordAndSessions() throws Exception {
        ClientDevice invalid = new ClientDevice("Browser", null);

        assertThatThrownBy(() -> studentCredentialService.changePassword(EMAIL, PASSWORD, NEW_PASSWORD, invalid))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(stored().getPassword()).isEqualTo(student.getPassword());
        assertThat(isAccepted(oldToken)).isTrue();
    }

    @Test
    void changingThePasswordKeepsAnEmailSavedAtTheSameTime() {
        Future<?> change = runDuring(
                "update student set email = '" + NEW_EMAIL + "' where id = " + student.getId(),
                () -> studentCredentialService.changePassword(EMAIL, PASSWORD, NEW_PASSWORD, DEVICE));

        assertThatThrownBy(() -> change.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(ApplicationException.class);
        assertThat(stored().getEmail()).isEqualTo(NEW_EMAIL);
        assertThat(stored().getPassword()).isEqualTo(student.getPassword());
    }

    @Test
    void generatingAPasswordKeepsAnEmailSavedAtTheSameTime() throws Exception {
        runDuring(
                        "update student set email = '" + NEW_EMAIL + "' where id = " + student.getId(),
                        () -> studentCredentialService.generatePassword(student.getId()))
                .get(10, TimeUnit.SECONDS);

        assertThat(stored().getEmail()).isEqualTo(NEW_EMAIL);
    }

    private void assertKeepsOverlappingChange(Runnable action) throws Exception {
        runDuring(
                        "update student set email = '" + NEW_EMAIL + "', password = 'changed' where id = "
                                + student.getId(),
                        action)
                .get(10, TimeUnit.SECONDS);

        assertThat(stored().getEmail()).isEqualTo(NEW_EMAIL);
        assertThat(stored().getPassword()).isEqualTo("changed");
    }

    /** Starts the action while the other change is written but not committed yet. */
    private Future<?> runDuring(String otherChange, Runnable action) {
        return new TransactionTemplate(transactionManager).execute(_ -> {
            jdbcTemplate.update(otherChange);
            Future<?> result = executor.submit(action);
            awaitALockedQuery();
            return result;
        });
    }

    private void awaitALockedQuery() {
        await().atMost(Duration.ofSeconds(10))
                .until(() -> jdbcTemplate.queryForObject(
                                "select count(*) from pg_stat_activity where wait_event_type = 'Lock'", Integer.class)
                        == 1);
    }

    private void requestEmailChange(String newEmail) {
        studentAccountService.requestEmailChange(new EmailChangeRequestVM(newEmail));
    }

    private EmailChangeCodes codes() {
        return emailChangeService.findCodes(student.getId()).orElseThrow();
    }

    private String confirm(EmailChangeCodes codes) {
        return studentAccountService
                .confirmEmailChange(
                        new EmailChangeConfirmVM(
                                codes.currentAddress().value(),
                                codes.newAddress().value()),
                        DEVICE)
                .token();
    }

    private void assertConfirmFails(EmailChangeCodes codes, ErrorCode expected) {
        assertFails(() -> confirm(codes), expected);
    }

    private void assertConfirmFails(String currentEmailCode, String newEmailCode, ErrorCode expected) {
        assertFails(
                () -> studentAccountService.confirmEmailChange(
                        new EmailChangeConfirmVM(currentEmailCode, newEmailCode), DEVICE),
                expected);
    }

    private void assertFails(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
    }

    private boolean isAccepted(String token) throws Exception {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        new JWTAuthenticationFilter(jwtUtil, userDetailsService, loginSessionService, handlerExceptionResolver)
                .doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        boolean accepted = SecurityContextHolder.getContext().getAuthentication() != null;
        logInAs(EMAIL);
        return accepted;
    }

    private void logInAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, null));
    }

    private Student saveStudent(String email) {
        return studentRepository.save(Student.builder()
                .email(email)
                .password(passwordEncoder.encode(PASSWORD))
                .active(true)
                .emailVerified(true)
                .build());
    }

    private void saveStaff(String email) {
        userRepository.save(User.builder().email(email).build());
    }

    private Student stored() {
        return studentRepository.findById(student.getId()).orElseThrow();
    }
}
