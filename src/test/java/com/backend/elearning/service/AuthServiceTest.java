package com.backend.elearning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.identity.internal.PasswordResetTokenStore;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.internal.VerificationCodeIssuer;
import com.backend.elearning.identity.model.AuthenticationPostVm;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.ResetPasswordVM;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.VerifyStudentVM;
import com.backend.elearning.identity.service.AuthenticationService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
public class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private JWTUtil jwtUtil;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private VerificationCodeIssuer verificationCodeIssuer;

    @Mock
    private RateLimiter rateLimiter;

    @Mock
    private PasswordResetTokenStore passwordResetTokenStore;

    private AuthenticationService authenticationService;

    @BeforeEach
    void beforeEach() {
        authenticationService = new AuthenticationService(
                userRepository,
                jwtUtil,
                studentRepository,
                authenticationManager,
                passwordEncoder,
                verificationCodeIssuer,
                rateLimiter,
                passwordResetTokenStore);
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
                .thenReturn(null);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));
        when(studentRepository.findByEmail(email)).thenReturn(Optional.empty());
        when(jwtUtil.issueToken(email, role.name())).thenReturn("mocked-token");

        // When
        AuthenticationVm result = authenticationService.login(request);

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
                .thenReturn(null);
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student));
        when(jwtUtil.issueToken(email, ERole.ROLE_STUDENT.name())).thenReturn("mocked-token");

        // When
        AuthenticationVm result = authenticationService.login(request);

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

        // When the authentication process is called, it does not throw any exceptions
        when(authenticationManager.authenticate(Mockito.any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(null);

        // When the user repository is queried, it returns a valid user
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));

        // When the student repository is queried, it returns an empty result
        when(studentRepository.findByEmail(email)).thenReturn(Optional.empty());

        // When the JWT utility is called to issue a token, it returns a mocked token
        when(jwtUtil.issueToken(email, role.name())).thenReturn("mocked-token");

        // When
        AuthenticationVm result = authenticationService.login(request);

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

        // When the authentication process is called, it does not throw any exceptions
        when(authenticationManager.authenticate(Mockito.any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(null);

        // When the user repository is queried, it returns an empty result
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

        // When the student repository is queried, it returns a valid student
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student));

        // When the JWT utility is called to issue a token, it returns a mocked token
        when(jwtUtil.issueToken(email, ERole.ROLE_STUDENT.name())).thenReturn("mocked-token");

        // When
        AuthenticationVm result = authenticationService.login(request);

        // Then
        assertNotNull(result);
        assertEquals("mocked-token", result.token());
        assertEquals(email, result.user().email());
        assertEquals(ERole.ROLE_STUDENT.name(), result.user().role());
    }

    @Test
    void login_shouldKeepTheAttemptCounted_whenPasswordIsWrong() {
        String email = "student@example.com";
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(studentWithCode(email, null)));
        when(authenticationManager.authenticate(Mockito.any())).thenThrow(new BadCredentialsException("wrong"));

        assertThrows(
                BadCredentialsException.class,
                () -> authenticationService.login(new AuthenticationPostVm(email, "wrong")));

        verify(rateLimiter).consume(RateLimitRule.LOGIN, email);
        verify(rateLimiter, never()).reset(RateLimitRule.LOGIN, email);
    }

    @Test
    void forgotPassword_shouldIssueACode() {
        String email = "student@example.com";
        Student student = studentWithCode(email, null);
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student));

        authenticationService.forgotPassword(email);

        verify(rateLimiter).consume(RateLimitRule.SEND_CODE, email);
        verify(verificationCodeIssuer).issue(student);
    }

    @Test
    void verify_shouldRejectAWrongOrMissingCode() {
        String email = "student@example.com";
        when(studentRepository.findByEmail(email))
                .thenReturn(Optional.of(studentWithCode(email, "123456")), Optional.of(studentWithCode(email, null)));

        for (int attempt = 0; attempt < 2; attempt++) {
            ApplicationException ex = assertThrows(
                    ApplicationException.class,
                    () -> authenticationService.verify(new VerifyStudentVM(email, "000000", "forgot")));
            assertEquals(ErrorCode.INVALID_CODE, ex.getErrorCode());
        }

        verifyNoInteractions(passwordResetTokenStore);
        verify(studentRepository, never()).save(Mockito.any());
    }

    @Test
    void verify_shouldReturnAResetToken_whenPasswordWasForgotten() {
        String email = "student@example.com";
        Student student = studentWithCode(email, "123456");
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student));
        when(passwordResetTokenStore.issue(email)).thenReturn("reset-token");

        assertEquals("reset-token", authenticationService.verify(new VerifyStudentVM(email, "123456", "forgot")));
        assertNull(student.getVerificationCode());
    }

    @Test
    void updatePassword_shouldRequireAValidToken() {
        String email = "student@example.com";
        Student student = studentWithCode(email, null);
        when(passwordResetTokenStore.redeem("reset-token")).thenReturn(Optional.of(email), Optional.empty());
        when(studentRepository.findByEmail(email)).thenReturn(Optional.of(student));
        when(passwordEncoder.encode("new-password")).thenReturn("encoded");
        ResetPasswordVM request = new ResetPasswordVM("reset-token", "new-password");

        authenticationService.updatePassword(request);
        assertEquals("encoded", student.getPassword());

        ApplicationException ex =
                assertThrows(ApplicationException.class, () -> authenticationService.updatePassword(request));
        assertEquals(ErrorCode.INVALID_CODE, ex.getErrorCode());
    }

    private Student studentWithCode(String email, String code) {
        return Student.builder()
                .email(email)
                .verificationCode(code)
                .verificationCodeExpiresAt(LocalDateTime.now().plusMinutes(5))
                .build();
    }
}
