package com.backend.elearning.identity.service;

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
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.identity.model.RegistrationPostVm;
import com.backend.elearning.identity.model.ResetPasswordVM;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserVm;
import com.backend.elearning.identity.model.VerifyStudentVM;
import java.util.Locale;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class AuthenticationService {

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final LoginSessionService loginSessionService;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;
    private final VerificationCodeIssuer verificationCodeIssuer;
    private final VerificationCodeStore verificationCodeStore;
    private final RateLimiter rateLimiter;
    private final PasswordResetTokenStore passwordResetTokenStore;
    private final StudentCredentialService studentCredentialService;
    private final MfaLoginService mfaLoginService;
    private final PasswordPolicyService passwordPolicyService;
    private final LoginLockService loginLockService;

    @Value("${ui.forgot-password.url}")
    protected String FORGOTPASSWORD_LINK;

    private static final String FORGOT_PASSWORD_TYPE = "forgot";

    public AuthenticationService(
            UserRepository userRepository,
            LoginSessionService loginSessionService,
            StudentRepository studentRepository,
            AuthenticationManager authenticationManager,
            PasswordEncoder passwordEncoder,
            VerificationCodeIssuer verificationCodeIssuer,
            VerificationCodeStore verificationCodeStore,
            RateLimiter rateLimiter,
            PasswordResetTokenStore passwordResetTokenStore,
            StudentCredentialService studentCredentialService,
            MfaLoginService mfaLoginService,
            PasswordPolicyService passwordPolicyService,
            LoginLockService loginLockService) {
        this.userRepository = userRepository;
        this.loginSessionService = loginSessionService;
        this.studentRepository = studentRepository;
        this.authenticationManager = authenticationManager;
        this.passwordEncoder = passwordEncoder;
        this.verificationCodeIssuer = verificationCodeIssuer;
        this.verificationCodeStore = verificationCodeStore;
        this.rateLimiter = rateLimiter;
        this.passwordResetTokenStore = passwordResetTokenStore;
        this.studentCredentialService = studentCredentialService;
        this.mfaLoginService = mfaLoginService;
        this.passwordPolicyService = passwordPolicyService;
        this.loginLockService = loginLockService;
    }

    /** @param siteRole the only role that can sign in on the site of the request */
    public AuthenticationVm login(AuthenticationPostVm request, ERole siteRole, ClientDevice device) {
        return loginLockService.attempt(request.email(), () -> checkPasswordAndLogIn(request, siteRole, device));
    }

    private AuthenticationVm checkPasswordAndLogIn(AuthenticationPostVm request, ERole siteRole, ClientDevice device) {
        Optional<User> user = userRepository.findByEmail(request.email());
        Optional<Student> student = studentRepository.findByEmail(request.email());
        if (!user.isPresent() && !student.isPresent()) {
            throw new ApplicationException(ErrorCode.AUTH_ERROR);
        }
        // Before the password, so the wrong site never tells that an account is deactivated, unverified or has MFA.
        ERole role = user.map(User::getRole).orElse(ERole.ROLE_STUDENT);
        if (role != siteRole) {
            throw new ApplicationException(ErrorCode.AUTH_ERROR);
        }
        // The account that the password was checked against. The ones above may have changed since they were loaded.
        MfaAccount account;
        try {
            account = (MfaAccount) authenticationManager
                    .authenticate(new UsernamePasswordAuthenticationToken(request.email(), request.password()))
                    .getPrincipal();
        } catch (BadCredentialsException _) {
            throw new ApplicationException(ErrorCode.AUTH_ERROR);
        } catch (DisabledException _) {
            boolean unverified = user.isEmpty() && !student.get().isEmailVerified();
            throw new ApplicationException(unverified ? ErrorCode.ACCOUNT_NOT_VERIFIED : ErrorCode.ACCOUNT_DISABLED);
        }
        if (account.isMfaOn()) {
            return mfaLoginService.challengeAfterPassword(account);
        }
        String token = loginSessionService.openWithPassword(account, device);
        return new AuthenticationVm(token, UserVm.fromAccount(account));
    }

    public AuthenticationVm register(RegistrationPostVm request, ERole siteRole, Locale language) {
        if (siteRole != ERole.ROLE_STUDENT) {
            throw new ApplicationException(ErrorCode.UNAUTHORIZED);
        }
        // Checked first, so a weak password uses up none of the few code requests.
        passwordPolicyService.requireAcceptable(request.password());
        rateLimiter.consume(RateLimitRule.SEND_CODE, request.email());
        Optional<User> userOptional = userRepository.findByEmail(request.email());
        if (userOptional.isPresent()) {
            throw new ApplicationException(ErrorCode.USER_EMAIL_DUPLICATED, request.email());
        }
        Long checkExisted = studentRepository.countByExistedEmail(request.email(), null);
        if (checkExisted > 0) {
            Student student = studentRepository.findByEmail(request.email()).orElseThrow();
            if (!student.isEmailVerified()) {
                verificationCodeIssuer.issue(student);
                throw new ApplicationException(ErrorCode.ACCOUNT_NOT_VERIFIED);
            }
            throw new ApplicationException(ErrorCode.USER_EMAIL_DUPLICATED, request.email());
        }
        Student student = Student.builder()
                .active(true)
                .firstName(request.firstName())
                .lastName(request.lastName())
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))
                .photo("")
                .active(false)
                .language(language)
                .build();
        verificationCodeIssuer.issue(student);
        return new AuthenticationVm(null, UserVm.fromModelStudent(student));
    }

    public String verify(VerifyStudentVM request) {
        rateLimiter.consume(RateLimitRule.VERIFY_CODE, request.email());
        Student student = studentRepository
                .findByEmail(request.email())
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, ""));
        requireNotDeactivated(student);
        verificationCodeStore
                .find(student.getId())
                .filter(code -> code.equals(request.verificationCode()))
                .orElseThrow(() -> new ApplicationException(ErrorCode.INVALID_CODE));
        // Issued before the code is deleted, so the code still works if this fails.
        String result = FORGOT_PASSWORD_TYPE.equals(request.type())
                ? passwordResetTokenStore.issue(student.getEmail())
                : "Success";
        verificationCodeStore.delete(student.getId());
        studentRepository.activate(student.getId());
        return result;
    }

    public void forgotPassword(String email) {
        rateLimiter.consume(RateLimitRule.SEND_CODE, email);
        Optional<Student> studentOptional = studentRepository.findByEmail(email);
        if (!studentOptional.isPresent()) {
            throw new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, email);
        }
        requireNotDeactivated(studentOptional.get());
        verificationCodeIssuer.issue(studentOptional.get());
    }

    public void updatePassword(ResetPasswordVM request) {
        // Checked first, because the token works only once.
        passwordPolicyService.requireAcceptable(request.password());
        String email = passwordResetTokenStore
                .redeem(request.email())
                .orElseThrow(() -> new ApplicationException(ErrorCode.INVALID_CODE));
        studentCredentialService.resetPassword(email, request.password());
        loginLockService.removeLock(email);
    }

    public void resendVerificationCode(String email) {
        rateLimiter.consume(RateLimitRule.SEND_CODE, email);
        Optional<Student> studentOptional = studentRepository.findByEmail(email);
        if (studentOptional.isPresent()) {
            Student student = studentOptional.get();
            if (student.isActive()) {
                throw new ApplicationException(ErrorCode.ACCOUNT_ALREADY_VERIFIED);
            }
            requireNotDeactivated(student);
            verificationCodeIssuer.issue(student);
        } else {
            throw new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, "");
        }
    }

    private void requireNotDeactivated(Student student) {
        if (!student.isActive() && student.isEmailVerified()) {
            throw new ApplicationException(ErrorCode.ACCOUNT_DISABLED);
        }
    }
}
