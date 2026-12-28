package com.backend.elearning.identity.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** The emails that staff users may take. Unlike the checks for students, it ignores case. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StaffEmails {

    UserRepository userRepository;
    StudentRepository studentRepository;

    /** @param userId the user who gets the email, or null for a new one */
    public void requireUnused(String email, @Nullable Long userId) {
        if (userRepository.existsByEmailIgnoringCase(email, userId)
                || studentRepository.existsByEmailIgnoreCase(email)) {
            throw new ApplicationException(ErrorCode.USER_EMAIL_DUPLICATED, email);
        }
    }
}
