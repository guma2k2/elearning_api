package com.backend.elearning.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;

import com.backend.elearning.RedisTestConfig;
import com.backend.elearning.TestConfig;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.identity.internal.PasswordResetTokenStore;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.StudentServiceImpl;
import com.backend.elearning.identity.internal.VerificationCodeIssuer;
import com.backend.elearning.identity.internal.VerificationCodeStore;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.RegistrationPostVm;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.VerifyStudentVM;
import java.util.Locale;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest
@ImportAutoConfiguration(DataRedisAutoConfiguration.class)
@Import({
    TestConfig.class,
    RedisTestConfig.class,
    AuthenticationService.class,
    StudentCredentialService.class,
    StudentServiceImpl.class,
    VerificationCodeIssuer.class,
    VerificationCodeStore.class,
    PasswordResetTokenStore.class,
    LoginSessionService.class,
    JWTUtil.class
})
@TestPropertySource(properties = "jwt.secret=test-secret-test-secret-test-secret-test-secret")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AccountCodesTest {

    private static final String EMAIL = "student@example.com";
    private static final String REGISTER = "register";
    private static final String FORGOT = "forgot";

    @MockitoBean
    private RateLimiter rateLimiter;

    @MockitoBean
    private PasswordPolicyService passwordPolicyService;

    @MockitoBean
    private LoginLockService loginLockService;

    @MockitoBean
    private AuthenticationManager authenticationManager;

    @MockitoBean
    private MfaLoginService mfaLoginService;

    @MockitoSpyBean
    private VerificationCodeStore verificationCodeStore;

    @Autowired
    private AuthenticationService authenticationService;

    @Autowired
    private StudentCredentialService studentCredentialService;

    @Autowired
    private StudentService studentService;

    @Autowired
    private StudentRepository studentRepository;

    @BeforeEach
    void register() {
        authenticationService.register(
                new RegistrationPostVm("An", "Tran", EMAIL, "secret-1"), ERole.ROLE_STUDENT, Locale.ENGLISH);
    }

    @AfterEach
    void cleanUp() {
        studentRepository.deleteAll();
    }

    @Test
    void registrationReturnsNoToken() {
        String email = "other@example.com";

        AuthenticationVm registered = authenticationService.register(
                new RegistrationPostVm("An", "Tran", email, "secret-1"), ERole.ROLE_STUDENT, Locale.ENGLISH);

        assertThat(registered.token()).isNull();
        assertThat(registered.user().email()).isEqualTo(email);
    }

    @Test
    void verifyingTheCodeActivatesANewAccount() {
        assertThat(stored().isActive()).isFalse();

        authenticationService.verify(new VerifyStudentVM(EMAIL, code(), REGISTER));

        assertThat(stored().isActive()).isTrue();
        assertThat(stored().isEmailVerified()).isTrue();
    }

    @Test
    void usedAndExpiredCodesAreRejected() {
        String used = code();
        authenticationService.verify(new VerifyStudentVM(EMAIL, used, REGISTER));
        assertFails(
                () -> authenticationService.verify(new VerifyStudentVM(EMAIL, used, FORGOT)), ErrorCode.INVALID_CODE);

        authenticationService.forgotPassword(EMAIL);
        String expired = code();
        // Redis removes the code once it expires.
        verificationCodeStore.delete(stored().getId());
        assertFails(
                () -> authenticationService.verify(new VerifyStudentVM(EMAIL, expired, FORGOT)),
                ErrorCode.INVALID_CODE);
    }

    @Test
    void unverifiedStudentGetsANewCode_whenTheOldOneHasExpired() {
        verificationCodeStore.delete(stored().getId());

        assertFails(
                () -> authenticationService.register(
                        new RegistrationPostVm("An", "Tran", EMAIL, "secret-1"), ERole.ROLE_STUDENT, Locale.ENGLISH),
                ErrorCode.ACCOUNT_NOT_VERIFIED);

        authenticationService.verify(new VerifyStudentVM(EMAIL, code(), REGISTER));
        assertThat(stored().isActive()).isTrue();
    }

    @Test
    void registrationIsNotSaved_whenTheCodeCannotBeStored() {
        String email = "other@example.com";
        doThrow(new RedisConnectionFailureException("down"))
                .when(verificationCodeStore)
                .save(any(), anyString());

        assertThatThrownBy(() -> authenticationService.register(
                        new RegistrationPostVm("An", "Tran", email, "secret-1"), ERole.ROLE_STUDENT, Locale.ENGLISH))
                .isInstanceOf(RedisConnectionFailureException.class);

        assertThat(studentRepository.findByEmail(email)).isEmpty();
    }

    @Test
    void deactivatedStudentCannotGetACode() {
        authenticationService.verify(new VerifyStudentVM(EMAIL, code(), REGISTER));
        studentService.updateStatusStudent(false, stored().getId());

        assertFails(() -> authenticationService.forgotPassword(EMAIL), ErrorCode.ACCOUNT_DISABLED);
        assertFails(() -> authenticationService.resendVerificationCode(EMAIL), ErrorCode.ACCOUNT_DISABLED);
    }

    @Test
    void codeSentBeforeTheDeactivationDoesNotReactivateTheAccount() {
        authenticationService.verify(new VerifyStudentVM(EMAIL, code(), REGISTER));
        authenticationService.forgotPassword(EMAIL);
        String code = code();
        studentService.updateStatusStudent(false, stored().getId());

        assertFails(
                () -> authenticationService.verify(new VerifyStudentVM(EMAIL, code, FORGOT)),
                ErrorCode.ACCOUNT_DISABLED);
        assertThat(stored().isActive()).isFalse();
    }

    @Test
    void accountDeactivatedBeforeItWasVerifiedStaysDeactivated() {
        String code = code();
        studentService.updateStatusStudent(false, stored().getId());

        assertFails(
                () -> authenticationService.verify(new VerifyStudentVM(EMAIL, code, REGISTER)),
                ErrorCode.ACCOUNT_DISABLED);
        assertThat(stored().isActive()).isFalse();
    }

    private String code() {
        return studentCredentialService
                .findVerificationCode(stored().getId())
                .orElseThrow()
                .value();
    }

    private Student stored() {
        return studentRepository.findByEmail(EMAIL).orElseThrow();
    }

    private void assertFails(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
    }
}
