package com.backend.elearning.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.identity.internal.PasswordResetTokenStore;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.internal.VerificationCodeIssuer;
import com.backend.elearning.identity.internal.VerificationCodeStore;
import com.backend.elearning.identity.model.AuthenticationPostVm;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.ResetPasswordVM;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.VerifyStudentVM;
import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
public class AuthServiceTest {

    private static final ClientDevice DEVICE = new ClientDevice("Browser", "203.0.113.7");

    @Mock
    private UserRepository userRepository;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private LoginSessionService loginSessionService;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private VerificationCodeIssuer verificationCodeIssuer;

    @Mock
    private VerificationCodeStore verificationCodeStore;

    @Mock
    private RateLimiter rateLimiter;

    @Mock
    private PasswordResetTokenStore passwordResetTokenStore;

    @Mock
    private StudentCredentialService studentCredentialService;

    @Mock
    private MfaLoginService mfaLoginService;

    @Mock
    private PasswordPolicyService passwordPolicyService;

    @Mock
    private LoginLockService loginLockService;

    private AuthenticationService authenticationService;

    @BeforeEach
    void beforeEach() {
        authenticationService = new AuthenticationService(
                userRepository,
                loginSessionService,
                studentRepository,
                authenticationManager,
                passwordEncoder,
                verificationCodeIssuer,
                verificationCodeStore,
                rateLimiter,
                passwordResetTokenStore,
                studentCredentialService,
                mfaLoginService,
                passwordPolicyService,
                loginLockService);
        lenient()
                .when(loginLockService.attempt(any(), any()))
                .thenAnswer(call -> call.<Supplier<?>>getArgument(1).get());
    }

    @Test
    void shouldAuthenticateAndReturnUserAuthenticationVm() {
        // Given
        String email = "user@example.com";
        String password = "password";
        ERole role = ERole.ROLE_STUDENT;

        AuthenticationPostVm request = new AuthenticationPostVm(email, password);
        User user = User.builder()
                .email(email)
                .role(role)
                .gender(EGender.FEMALE)
                .dateOfBirth(LocalDate.of(2002, 12, 12))
                .build();

        when(authenticationManager.authenticate(Mockito.any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new TestingAuthenticationToken(user, null));
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));
        when(studentRepository.findByEmail(email)).thenReturn(Optional.empty());
        when(loginSessionService.openWithPassword(user, DEVICE)).thenReturn("mocked-token");

        // When
        AuthenticationVm result = authenticationService.login(request, ERole.ROLE_STUDENT, DEVICE);

        // Then
        assertNotNull(result);
        assertEquals("mocked-token", result.token());
        assertEquals(email, result.user().email());
        assertEquals(role.name(), result.user().role());
    }

    @Test
    void shouldAuthenticateAndReturnStudentAuthenticationVm() {
        // Given
        String email = "student@example.com";
        String password = "password";

        AuthenticationPostVm request = new AuthenticationPostVm(email, password);
        Student student = Student.builder()
                .email(email)
                .gender(EGender.FEMALE)
                .dateOfBirth(LocalDate.of(2002, 12, 12))
                .build();

        when(authenticationManager.authenticate(Mockito.any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new TestingAuthenticationToken(student, null));
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student));
        when(loginSessionService.openWithPassword(student, DEVICE)).thenReturn("mocked-token");

        // When
        AuthenticationVm result = authenticationService.login(request, ERole.ROLE_STUDENT, DEVICE);

        // Then
        assertNotNull(result);
        assertEquals("mocked-token", result.token());
        assertEquals(email, result.user().email());
        assertEquals(ERole.ROLE_STUDENT.name(), result.user().role());
    }

    @Test
    void login_shouldReturnAuthenticationVmForUser_whenValidUserCredentialsProvided() {
        // Given
        String email = "user@example.com";
        String password = "password";
        ERole role = ERole.ROLE_STUDENT;

        AuthenticationPostVm request = new AuthenticationPostVm(email, password);
        User user = User.builder()
                .email(email)
                .role(role)
                .gender(EGender.FEMALE)
                .dateOfBirth(LocalDate.of(2002, 12, 12))
                .build();

        // When the authentication process is called, it returns the checked account
        when(authenticationManager.authenticate(Mockito.any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new TestingAuthenticationToken(user, null));

        // When the user repository is queried, it returns a valid user
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));

        // When the student repository is queried, it returns an empty result
        when(studentRepository.findByEmail(email)).thenReturn(Optional.empty());

        // When a session is opened for the checked account, it returns a mocked token
        when(loginSessionService.openWithPassword(user, DEVICE)).thenReturn("mocked-token");

        // When
        AuthenticationVm result = authenticationService.login(request, ERole.ROLE_STUDENT, DEVICE);

        // Then
        assertNotNull(result);
        assertEquals("mocked-token", result.token());
        assertEquals(email, result.user().email());
        assertEquals(role.name(), result.user().role());
    }

    @Test
    void login_shouldReturnAuthenticationVmForStudent_whenValidStudentCredentialsProvided() {
        // Given
        String email = "student@example.com";
        String password = "password";

        AuthenticationPostVm request = new AuthenticationPostVm(email, password);
        Student student = Student.builder()
                .email(email)
                .gender(EGender.FEMALE)
                .dateOfBirth(LocalDate.of(2002, 12, 12))
                .build();

        // When the authentication process is called, it returns the checked account
        when(authenticationManager.authenticate(Mockito.any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new TestingAuthenticationToken(student, null));

        // When the user repository is queried, it returns an empty result
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

        // When the student repository is queried, it returns a valid student
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student));

        // When a session is opened for the checked account, it returns a mocked token
        when(loginSessionService.openWithPassword(student, DEVICE)).thenReturn("mocked-token");

        // When
        AuthenticationVm result = authenticationService.login(request, ERole.ROLE_STUDENT, DEVICE);

        // Then
        assertNotNull(result);
        assertEquals("mocked-token", result.token());
        assertEquals(email, result.user().email());
        assertEquals(ERole.ROLE_STUDENT.name(), result.user().role());
    }

    @Test
    void login_shouldFailAsPartOfTheAttempt_whenPasswordIsWrong() {
        String email = "student@example.com";
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student(email)));
        when(authenticationManager.authenticate(Mockito.any())).thenThrow(new BadCredentialsException("wrong"));

        ApplicationException ex = assertThrows(
                ApplicationException.class,
                () -> authenticationService.login(
                        new AuthenticationPostVm(email, "wrong"), ERole.ROLE_STUDENT, DEVICE));

        assertEquals(ErrorCode.AUTH_ERROR, ex.getErrorCode());
        verify(loginLockService).attempt(eq(email), any());
        verifyNoInteractions(loginSessionService, rateLimiter);
    }

    @Test
    void forgotPassword_shouldIssueACode() {
        String email = "student@example.com";
        Student student = student(email);
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student));

        authenticationService.forgotPassword(email);

        verify(rateLimiter).consume(RateLimitRule.SEND_CODE, email);
        verify(verificationCodeIssuer).issue(student);
    }

    @Test
    void verify_shouldRejectAWrongOrMissingCode() {
        String email = "student@example.com";
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student(email)));
        when(verificationCodeStore.find(7L)).thenReturn(Optional.of("123456"), Optional.empty());

        for (int attempt = 0; attempt < 2; attempt++) {
            ApplicationException ex = assertThrows(
                    ApplicationException.class,
                    () -> authenticationService.verify(new VerifyStudentVM(email, "000000", "forgot")));
            assertEquals(ErrorCode.INVALID_CODE, ex.getErrorCode());
        }

        verifyNoInteractions(passwordResetTokenStore);
        verify(verificationCodeStore, never()).delete(Mockito.any());
        verify(studentRepository, never()).activate(Mockito.any());
    }

    @Test
    void verify_shouldReturnAResetToken_whenPasswordWasForgotten() {
        String email = "student@example.com";
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student(email)));
        when(verificationCodeStore.find(7L)).thenReturn(Optional.of("123456"));
        when(passwordResetTokenStore.issue(email)).thenReturn("reset-token");

        assertEquals("reset-token", authenticationService.verify(new VerifyStudentVM(email, "123456", "forgot")));
        verify(verificationCodeStore).delete(7L);
        verify(studentRepository).activate(7L);
    }

    @Test
    void updatePassword_shouldRequireAValidToken() {
        String email = "student@example.com";
        when(passwordResetTokenStore.redeem("reset-token")).thenReturn(Optional.of(email), Optional.empty());
        ResetPasswordVM request = new ResetPasswordVM("reset-token", "new-password");

        authenticationService.updatePassword(request);
        verify(studentCredentialService).resetPassword(email, "new-password");

        ApplicationException ex =
                assertThrows(ApplicationException.class, () -> authenticationService.updatePassword(request));
        assertEquals(ErrorCode.INVALID_CODE, ex.getErrorCode());
        verifyNoMoreInteractions(studentCredentialService);
    }

    private Student student(String email) {
        return Student.builder().id(7L).email(email).build();
    }
}
