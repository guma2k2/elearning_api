package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.api.EmailChangeRequestedEvent;
import com.backend.elearning.identity.internal.EmailChangeRepository;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.internal.VerificationCodeIssuer;
import com.backend.elearning.identity.model.EmailChange;
import com.backend.elearning.identity.model.EmailChangeCodes;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.StudentSecret;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EmailChangeService {

    StudentRepository studentRepository;
    UserRepository userRepository;
    EmailChangeRepository emailChangeRepository;
    VerificationCodeIssuer verificationCodeIssuer;
    ApplicationEventPublisher eventPublisher;

    /** Replaces any earlier request. The codes are emailed once this transaction has committed. */
    @Transactional
    public void request(String currentEmail, String newEmail) {
        Student student = findStudentForUpdate(currentEmail);
        if (newEmail.equals(student.getEmail())) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        requireUnusedEmail(newEmail, student.getId());
        String currentEmailCode = verificationCodeIssuer.newCode();
        String newEmailCode = verificationCodeIssuer.newCode();
        while (newEmailCode.equals(currentEmailCode)) {
            newEmailCode = verificationCodeIssuer.newCode();
        }
        EmailChange change =
                emailChangeRepository.findByStudentId(student.getId()).orElseGet(EmailChange::new);
        change.setStudent(student);
        change.setNewEmail(newEmail);
        change.setCurrentEmailCode(currentEmailCode);
        change.setNewEmailCode(newEmailCode);
        change.setExpiresAt(LocalDateTime.now().plus(VerificationCodeIssuer.TIME_TO_LIVE));
        emailChangeRepository.save(change);
        eventPublisher.publishEvent(new EmailChangeRequestedEvent(student.getId()));
    }

    @Transactional
    public Student confirm(String currentEmail, String currentEmailCode, String newEmailCode) {
        Student student = findStudentForUpdate(currentEmail);
        EmailChange change = emailChangeRepository
                .findByStudentId(student.getId())
                .filter(pending -> pending.getCurrentEmailCode().equals(currentEmailCode)
                        && pending.getNewEmailCode().equals(newEmailCode))
                .orElseThrow(() -> new ApplicationException(ErrorCode.INVALID_CODE));
        if (change.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ApplicationException(ErrorCode.CODE_EXPIRED);
        }
        String newEmail = change.getNewEmail();
        requireUnusedEmail(newEmail, student.getId());
        student.setEmail(newEmail);
        student.endLogins();
        emailChangeRepository.delete(change);
        try {
            return studentRepository.saveAndFlush(student);
        } catch (DataIntegrityViolationException _) {
            // Another student took the email after the check above.
            throw new ApplicationException(ErrorCode.USER_EMAIL_DUPLICATED, newEmail);
        }
    }

    /** Empty when the change has already been confirmed. */
    @Transactional(readOnly = true)
    public Optional<EmailChangeCodes> findCodes(Long studentId) {
        return emailChangeRepository
                .findByStudentId(studentId)
                .map(change -> new EmailChangeCodes(
                        new StudentSecret(change.getStudent().getEmail(), change.getCurrentEmailCode()),
                        new StudentSecret(change.getNewEmail(), change.getNewEmailCode())));
    }

    private Student findStudentForUpdate(String email) {
        return studentRepository
                .findByEmailForUpdate(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.UNAUTHORIZED));
    }

    private void requireUnusedEmail(String email, Long studentId) {
        if (studentRepository.countByExistedEmail(email, studentId) > 0
                || userRepository.countByExistedEmail(email, null) > 0) {
            throw new ApplicationException(ErrorCode.USER_EMAIL_DUPLICATED, email);
        }
    }
}
