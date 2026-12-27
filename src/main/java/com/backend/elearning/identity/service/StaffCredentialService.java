package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.model.User;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StaffCredentialService {

    UserRepository userRepository;
    StudentRepository studentRepository;
    PasswordEncoder passwordEncoder;
    LoginSessionService loginSessionService;

    /** Logs the staff user out everywhere except on the device that made the change. */
    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        User user = lockWithPassword(userId, currentPassword);
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        loginSessionService.endOthersOfStaff(userId, SecurityUtils.currentSessionId());
    }

    /** Logs the staff user out everywhere. */
    @Transactional
    public void changeEmail(Long userId, String currentPassword, String newEmail) {
        User user = lockWithPassword(userId, currentPassword);
        if (newEmail.equals(user.getEmail())) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        if (userRepository.countByExistedEmail(newEmail, userId) > 0
                || studentRepository.countByExistedEmail(newEmail, null) > 0) {
            throw new ApplicationException(ErrorCode.USER_EMAIL_DUPLICATED, newEmail);
        }
        user.setEmail(newEmail);
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException _) {
            // Another staff user took the email after the check above.
            throw new ApplicationException(ErrorCode.USER_EMAIL_DUPLICATED, newEmail);
        }
        loginSessionService.endAllOfStaff(userId);
    }

    @Transactional
    public void requirePassword(Long userId, String currentPassword) {
        lockWithPassword(userId, currentPassword);
    }

    private User lockWithPassword(Long userId, String currentPassword) {
        User user = userRepository
                .findByIdForUpdate(userId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.UNAUTHORIZED));
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new ApplicationException(ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }
        return user;
    }
}
