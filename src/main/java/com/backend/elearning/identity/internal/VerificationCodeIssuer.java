package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.api.VerificationCodeRequestedEvent;
import com.backend.elearning.identity.model.Student;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class VerificationCodeIssuer {

    static final int MIN_CODE = 100_000;
    static final int MAX_CODE = 1_000_000;
    public static final Duration TIME_TO_LIVE = Duration.ofMinutes(15);

    SecureRandom secureRandom = new SecureRandom();
    StudentRepository studentRepository;
    ApplicationEventPublisher eventPublisher;

    /** Saves the student with a new code. The code is emailed once this transaction has committed. */
    @Transactional
    public void issue(Student student) {
        String code = newCode();
        LocalDateTime expiresAt = LocalDateTime.now().plus(TIME_TO_LIVE);
        if (student.getId() == null) {
            student.setVerificationCode(code);
            student.setVerificationCodeExpiresAt(expiresAt);
            studentRepository.save(student);
        } else {
            studentRepository.updateVerificationCode(student.getId(), code, expiresAt);
        }
        eventPublisher.publishEvent(new VerificationCodeRequestedEvent(student.getId()));
    }

    public String newCode() {
        return String.valueOf(secureRandom.nextInt(MIN_CODE, MAX_CODE));
    }
}
