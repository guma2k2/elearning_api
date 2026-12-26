package com.backend.elearning.identity.service;

import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.EmailChangeConfirmVM;
import com.backend.elearning.identity.model.EmailChangeRequestVM;
import com.backend.elearning.identity.model.PasswordChangeVM;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.UserVm;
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
    RateLimiter rateLimiter;
    JWTUtil jwtUtil;

    public AuthenticationVm changePassword(PasswordChangeVM request) {
        String email = SecurityUtils.currentUserEmail();
        rateLimiter.consume(RateLimitRule.STUDENT_PASSWORD_CHANGE, email);
        Student student =
                studentCredentialService.changePassword(email, request.currentPassword(), request.newPassword());
        rateLimiter.reset(RateLimitRule.STUDENT_PASSWORD_CHANGE, email);
        return signedIn(student);
    }

    public void requestEmailChange(EmailChangeRequestVM request) {
        String email = SecurityUtils.currentUserEmail();
        rateLimiter.consume(RateLimitRule.STUDENT_EMAIL_CHANGE_REQUEST, email);
        emailChangeService.request(email, request.newEmail());
    }

    public AuthenticationVm confirmEmailChange(EmailChangeConfirmVM request) {
        String email = SecurityUtils.currentUserEmail();
        rateLimiter.consume(RateLimitRule.STUDENT_EMAIL_CHANGE_CONFIRM, email);
        return signedIn(emailChangeService.confirm(email, request.currentEmailCode(), request.newEmailCode()));
    }

    private AuthenticationVm signedIn(Student student) {
        return new AuthenticationVm(jwtUtil.issueToken(student), UserVm.fromModelStudent(student));
    }
}
