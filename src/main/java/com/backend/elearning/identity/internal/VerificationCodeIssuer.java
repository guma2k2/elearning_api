package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.api.VerificationCodeRequestedEvent;
import com.backend.elearning.identity.model.Student;
import java.security.SecureRandom;
import java.time.Duration;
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
    VerificationCodeStore verificationCodeStore;
    ApplicationEventPublisher eventPublisher;

    /** Saves a new student and stores a new code. The code is emailed once this transaction has committed. */
    @Transactional
    public void issue(Student student) {
        if (student.getId() == null) {
            studentRepository.save(student);
        }
        verificationCodeStore.save(student.getId(), newCode());
        eventPublisher.publishEvent(new VerificationCodeRequestedEvent(student.getId()));
    }

    public String newCode() {
        return String.valueOf(secureRandom.nextInt(MIN_CODE, MAX_CODE));
    }
}
