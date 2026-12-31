package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.SocialStudentRegistrar;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.internal.oauth.OauthClient;
import com.backend.elearning.identity.internal.oauth.OauthUserInfo;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.OauthProvider;
import com.backend.elearning.identity.model.OutboundAuthenticationVM;
import com.backend.elearning.identity.model.SocialLoginStart;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.UserVm;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SocialLoginService {

    static final int STATE_BYTES = 32;

    SecureRandom secureRandom = new SecureRandom();
    List<OauthClient> oauthClients;
    UserRepository userRepository;
    StudentRepository studentRepository;
    SocialStudentRegistrar socialStudentRegistrar;
    LoginSessionService loginSessionService;
    MfaLoginService mfaLoginService;

    /** @param siteRole the only role that can sign in on the site of the request */
    public SocialLoginStart start(String registrationId, ERole siteRole) {
        requireStudentSite(siteRole);
        byte[] randomBytes = new byte[STATE_BYTES];
        secureRandom.nextBytes(randomBytes);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        return new SocialLoginStart(findClient(registrationId).buildAuthorizationUrl(state), state);
    }

    /**
     * @param siteRole the only role that can sign in on the site of the request
     * @param language of the request, for a new account
     */
    public AuthenticationVm authenticate(
            OutboundAuthenticationVM request,
            @Nullable String savedState,
            ERole siteRole,
            ClientDevice device,
            Locale language) {
        requireStudentSite(siteRole);
        if (!request.state().equals(savedState)) {
            throw new ApplicationException(ErrorCode.INVALID_OAUTH_STATE);
        }
        return signIn(findClient(request.registrationId()), request.code(), device, language);
    }

    /** Used by the current UI, which sends no state. Remove it once the UI calls {@link #authenticate}. */
    public AuthenticationVm authenticateWithGoogle(String code, ERole siteRole, ClientDevice device, Locale language) {
        requireStudentSite(siteRole);
        return signIn(findClient(OauthProvider.GOOGLE.name()), code, device, language);
    }

    private AuthenticationVm signIn(OauthClient client, String code, ClientDevice device, Locale language) {
        OauthUserInfo userInfo = client.fetchUser(code);
        if (userInfo.email() == null || !userInfo.emailVerified()) {
            throw new ApplicationException(ErrorCode.OAUTH_EMAIL_NOT_VERIFIED, client.provider());
        }
        if (userRepository.findByEmail(userInfo.email()).isPresent()) {
            throw new ApplicationException(ErrorCode.STAFF_PASSWORD_LOGIN_REQUIRED);
        }
        Student student = studentRepository
                .findByEmail(userInfo.email())
                .orElseGet(() -> socialStudentRegistrar.register(userInfo, client.provider(), language));
        requireActive(student);
        if (student.isMfaOn()) {
            return mfaLoginService.challengeAfterProvider(student);
        }
        String token = loginSessionService.openWithProvider(student, device);
        return new AuthenticationVm(token, UserVm.fromModelStudent(student));
    }

    private static void requireStudentSite(ERole siteRole) {
        if (siteRole != ERole.ROLE_STUDENT) {
            throw new ApplicationException(ErrorCode.STAFF_PASSWORD_LOGIN_REQUIRED);
        }
    }

    private void requireActive(Student student) {
        if (student.isActive()) {
            return;
        }
        // Whoever registered this email never proved they own it, but may know its password.
        throw new ApplicationException(
                student.isEmailVerified() ? ErrorCode.ACCOUNT_DISABLED : ErrorCode.ACCOUNT_NOT_VERIFIED);
    }

    private OauthClient findClient(String registrationId) {
        return oauthClients.stream()
                .filter(client -> client.provider().name().equalsIgnoreCase(registrationId))
                .findFirst()
                .orElseThrow(() -> new ApplicationException(ErrorCode.INVALID_PROVIDER, registrationId));
    }
}
