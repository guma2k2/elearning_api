package com.backend.elearning.identity.service;

import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.internal.CurrentStaff;
import com.backend.elearning.identity.model.PasswordChangeVM;
import com.backend.elearning.identity.model.StaffEmailChangeVM;
import com.backend.elearning.identity.model.UserPutVm;
import com.backend.elearning.identity.model.UserVm;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/**
 * Changes to the password and email of staff users. Changes to the own ones need the current password, and count towards
 * the same attempt limit as other changes that need it.
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StaffAccountService {

    StaffCredentialService staffCredentialService;
    PasswordPolicyService passwordPolicyService;
    LoginLockService loginLockService;
    UserService userService;
    RateLimiter rateLimiter;

    public void changePassword(PasswordChangeVM request) {
        Long userId = CurrentStaff.id();
        passwordPolicyService.requireAcceptable(request.newPassword());
        countAttempt(userId);
        staffCredentialService.changePassword(userId, request.currentPassword(), request.newPassword());
        resetAttempts(userId);
        loginLockService.removeLock(SecurityUtils.currentUserEmail());
    }

    /** The staff update. It accepts a password only from an admin, for another staff user. */
    public UserVm update(UserPutVm request, Long userId) {
        UserVm updated = userService.update(request, userId);
        if (request.password() != null && !request.password().isBlank()) {
            loginLockService.removeLock(updated.email());
        }
        return updated;
    }

    public void changeEmail(StaffEmailChangeVM request) {
        Long userId = CurrentStaff.id();
        countAttempt(userId);
        staffCredentialService.changeEmail(userId, request.currentPassword(), request.newEmail());
        resetAttempts(userId);
    }

    /** For changes in other modules that a stolen session alone must not be able to make. */
    public void requireCurrentPassword(String currentPassword) {
        Long userId = CurrentStaff.id();
        countAttempt(userId);
        staffCredentialService.requirePassword(userId, currentPassword);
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
