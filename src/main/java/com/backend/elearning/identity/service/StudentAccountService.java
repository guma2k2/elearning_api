package com.backend.elearning.identity.service;

import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.EmailChangeConfirmVM;
import com.backend.elearning.identity.model.EmailChangeRequestVM;
import com.backend.elearning.identity.model.PasswordChangeVM;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/**
 * Changes to the logged-in student's own email and password. They have their own rate limit rules: the public login and
 * code endpoints count any text sent as the email, so with a shared rule each side could use up the other's attempts.
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StudentAccountService {

    StudentCredentialService studentCredentialService;
    EmailChangeService emailChangeService;
    PasswordPolicyService passwordPolicyService;
    LoginLockService loginLockService;
    RateLimiter rateLimiter;

    public AuthenticationVm changePassword(PasswordChangeVM request, ClientDevice device) {
        String email = SecurityUtils.currentUserEmail();
        passwordPolicyService.requireAcceptable(request.newPassword());
        rateLimiter.consume(RateLimitRule.STUDENT_PASSWORD_CHANGE, email);
        AuthenticationVm changed = studentCredentialService.changePassword(
                email, request.currentPassword(), request.newPassword(), device);
        rateLimiter.reset(RateLimitRule.STUDENT_PASSWORD_CHANGE, email);
        loginLockService.removeLock(email);
        return changed;
    }

    public void requestEmailChange(EmailChangeRequestVM request) {
        String email = SecurityUtils.currentUserEmail();
        rateLimiter.consume(RateLimitRule.STUDENT_EMAIL_CHANGE_REQUEST, email);
        emailChangeService.request(email, request.newEmail());
    }

    public AuthenticationVm confirmEmailChange(EmailChangeConfirmVM request, ClientDevice device) {
        String email = SecurityUtils.currentUserEmail();
        rateLimiter.consume(RateLimitRule.STUDENT_EMAIL_CHANGE_CONFIRM, email);
        return emailChangeService.confirm(email, request.currentEmailCode(), request.newEmailCode(), device);
    }
}
