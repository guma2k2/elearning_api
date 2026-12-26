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

/** Changes to the logged-in student's own email and password. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StudentAccountService {

    // Counted apart from login and forgot-password, so a stolen token cannot block those for the student.
    static final String PASSWORD_CHANGE_KEY = "password-change:";
    static final String EMAIL_CHANGE_KEY = "email-change:";

    StudentCredentialService studentCredentialService;
    EmailChangeService emailChangeService;
    RateLimiter rateLimiter;

    public AuthenticationVm changePassword(PasswordChangeVM request, ClientDevice device) {
        String email = SecurityUtils.currentUserEmail();
        rateLimiter.consume(RateLimitRule.LOGIN, PASSWORD_CHANGE_KEY + email);
        AuthenticationVm changed = studentCredentialService.changePassword(
                email, request.currentPassword(), request.newPassword(), device);
        rateLimiter.reset(RateLimitRule.LOGIN, PASSWORD_CHANGE_KEY + email);
        return changed;
    }

    public void requestEmailChange(EmailChangeRequestVM request) {
        String email = SecurityUtils.currentUserEmail();
        rateLimiter.consume(RateLimitRule.SEND_CODE, EMAIL_CHANGE_KEY + email);
        emailChangeService.request(email, request.newEmail());
    }

    public AuthenticationVm confirmEmailChange(EmailChangeConfirmVM request, ClientDevice device) {
        String email = SecurityUtils.currentUserEmail();
        rateLimiter.consume(RateLimitRule.VERIFY_CODE, EMAIL_CHANGE_KEY + email);
        return emailChangeService.confirm(email, request.currentEmailCode(), request.newEmailCode(), device);
    }
}
