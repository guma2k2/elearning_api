package com.backend.elearning.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.api.SocialStudentRegisteredEvent;
import com.backend.elearning.identity.internal.SocialStudentRegistrar;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.internal.oauth.OauthClient;
import com.backend.elearning.identity.internal.oauth.OauthUserInfo;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.OutboundAuthenticationVM;
import com.backend.elearning.identity.model.SocialLoginStart;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserVm;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class SocialLoginServiceTest {

    private static final Locale VIETNAMESE = Locale.of("vi");
    private static final String EMAIL = "student@example.com";
    private static final String STATE = "state-1";
    private static final ClientDevice DEVICE = new ClientDevice("Browser", "203.0.113.7");

    @Mock
    private OauthClient githubClient;

    @Mock
    private UserRepository userRepository;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private LoginSessionService loginSessionService;

    @Mock
    private MfaLoginService mfaLoginService;

    private SocialLoginService socialLoginService;

    @BeforeEach
    void setUp() {
        lenient().when(githubClient.provider()).thenReturn(OauthProvider.GITHUB);
        lenient()
                .when(loginSessionService.openWithProvider(any(Student.class), eq(DEVICE)))
                .thenReturn("token");
        SocialStudentRegistrar registrar =
                new SocialStudentRegistrar(studentRepository, passwordEncoder, eventPublisher);
        socialLoginService = new SocialLoginService(
                List.of(githubClient),
                userRepository,
                studentRepository,
                registrar,
                loginSessionService,
                mfaLoginService);
    }

    @Test
    void startUsesANewStateEachTime() {
        when(githubClient.buildAuthorizationUrl(anyString()))
                .thenAnswer(call -> "https://login?" + call.getArgument(0));

        SocialLoginStart first = socialLoginService.start("github", ERole.ROLE_STUDENT);
        SocialLoginStart second = socialLoginService.start("github", ERole.ROLE_STUDENT);

        assertThat(first.authorizationUrl()).endsWith(first.state());
        assertThat(first.state()).isNotEqualTo(second.state());
    }

    @Test
    void unknownProviderIsRejected() {
        assertFails(() -> socialLoginService.start("myspace", ERole.ROLE_STUDENT), ErrorCode.INVALID_PROVIDER);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "another-state"})
    void loginStartedElsewhereIsRejected(String savedState) {
        assertFails(
                () -> socialLoginService.authenticate(
                        request(), savedState, ERole.ROLE_STUDENT, DEVICE, Locale.ENGLISH),
                ErrorCode.INVALID_OAUTH_STATE);
        verify(githubClient, never()).fetchUser(any());
    }

    @Test
    void firstLoginCreatesAStudentAndAnnouncesItWithoutAPassword() {
        givenGithubUser(new OauthUserInfo(EMAIL, true, "A name far longer than the column", null, "photo"));
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(studentRepository.save(any())).thenAnswer(call -> {
            Student student = call.getArgument(0);
            student.setId(7L);
            return student;
        });

        assertThat(socialLoginService
                        .authenticate(request(), STATE, ERole.ROLE_STUDENT, DEVICE, VIETNAMESE)
                        .token())
                .isEqualTo("token");

        ArgumentCaptor<Student> saved = ArgumentCaptor.forClass(Student.class);
        verify(studentRepository).save(saved.capture());
        assertThat(saved.getValue().isActive()).isTrue();
        assertThat(saved.getValue().getPassword()).isEqualTo("encoded");
        assertThat(saved.getValue().getFirstName()).hasSize(20);
        assertThat(saved.getValue().getLastName()).isEmpty();
        assertThat(saved.getValue().isEmailVerified()).isTrue();
        assertThat(saved.getValue().getLanguage()).isEqualTo(VIETNAMESE);
        verify(eventPublisher).publishEvent(new SocialStudentRegisteredEvent(7L, OauthProvider.GITHUB));
    }

    @Test
    void existingStudentIsSignedInWithoutAnotherEmail() {
        givenGithubUser(verifiedUser());
        givenStudent(true, true);

        UserVm user = socialLoginService
                .authenticate(request(), STATE, ERole.ROLE_STUDENT, DEVICE, VIETNAMESE)
                .user();

        assertThat(user.email()).isEqualTo(EMAIL);
        assertThat(user.language()).isEqualTo("en");

        verify(studentRepository, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void unverifiedEmailIsRejected() {
        givenGithubUser(new OauthUserInfo(EMAIL, false, "A", "B", null));
        assertFails(
                () -> socialLoginService.authenticate(request(), STATE, ERole.ROLE_STUDENT, DEVICE, Locale.ENGLISH),
                ErrorCode.OAUTH_EMAIL_NOT_VERIFIED);
    }

    @Test
    void missingEmailIsRejected() {
        givenGithubUser(new OauthUserInfo(null, false, "A", "B", null));
        assertFails(
                () -> socialLoginService.authenticate(request(), STATE, ERole.ROLE_STUDENT, DEVICE, Locale.ENGLISH),
                ErrorCode.OAUTH_EMAIL_NOT_VERIFIED);
    }

    @Test
    void staffMustUseTheirPassword() {
        givenGithubUser(verifiedUser());
        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(User.builder().email(EMAIL).build()));
        assertFails(
                () -> socialLoginService.authenticate(request(), STATE, ERole.ROLE_STUDENT, DEVICE, Locale.ENGLISH),
                ErrorCode.STAFF_PASSWORD_LOGIN_REQUIRED);
    }

    @Test
    void studentWhoNeverVerifiedIsRejected() {
        givenGithubUser(verifiedUser());
        givenStudent(false, false);
        assertFails(
                () -> socialLoginService.authenticate(request(), STATE, ERole.ROLE_STUDENT, DEVICE, Locale.ENGLISH),
                ErrorCode.ACCOUNT_NOT_VERIFIED);
    }

    @Test
    void deactivatedStudentIsRejected() {
        givenGithubUser(verifiedUser());
        givenStudent(false, true);
        assertFails(
                () -> socialLoginService.authenticate(request(), STATE, ERole.ROLE_STUDENT, DEVICE, Locale.ENGLISH),
                ErrorCode.ACCOUNT_DISABLED);
    }

    private OutboundAuthenticationVM request() {
        return new OutboundAuthenticationVM("code-1", STATE, "github");
    }

    private OauthUserInfo verifiedUser() {
        return new OauthUserInfo(EMAIL, true, "A", "B", null);
    }

    private void givenGithubUser(OauthUserInfo userInfo) {
        when(githubClient.fetchUser("code-1")).thenReturn(userInfo);
    }

    private void givenStudent(boolean active, boolean emailVerified) {
        when(studentRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(Student.builder()
                        .email(EMAIL)
                        .active(active)
                        .emailVerified(emailVerified)
                        .build()));
    }

    private void assertFails(Runnable action, ErrorCode errorCode) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(errorCode));
    }
}
