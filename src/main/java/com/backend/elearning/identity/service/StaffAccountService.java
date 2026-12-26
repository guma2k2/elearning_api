package com.backend.elearning.identity.service;

import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.identity.internal.CurrentStaff;
import com.backend.elearning.identity.model.PasswordChangeVM;
import com.backend.elearning.identity.model.StaffEmailChangeVM;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/** Changes to the logged-in staff user's own password and email. Both count towards the same attempt limit. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StaffAccountService {

    StaffCredentialService staffCredentialService;
    PasswordPolicyService passwordPolicyService;
    RateLimiter rateLimiter;

    public void changePassword(PasswordChangeVM request) {
        Long userId = CurrentStaff.id();
        passwordPolicyService.requireAcceptable(request.newPassword());
        countAttempt(userId);
        staffCredentialService.changePassword(userId, request.currentPassword(), request.newPassword());
        resetAttempts(userId);
    }

    public void changeEmail(StaffEmailChangeVM request) {
        Long userId = CurrentStaff.id();
        countAttempt(userId);
        staffCredentialService.changeEmail(userId, request.currentPassword(), request.newEmail());
        resetAttempts(userId);
    }

    // Counted by id, because an email change would otherwise start a new count.
    private void countAttempt(Long userId) {
        rateLimiter.consume(RateLimitRule.STAFF_CREDENTIALS, userId.toString());
    }

    private void resetAttempts(Long userId) {
        rateLimiter.reset(RateLimitRule.STAFF_CREDENTIALS, userId.toString());
    }
}
