package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.api.EmailChangeRequestedEvent;
import com.backend.elearning.identity.internal.EmailChangeStore;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.internal.VerificationCodeIssuer;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.EmailChangeCodes;
import com.backend.elearning.identity.model.PendingEmailChange;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.StudentSecret;
import com.backend.elearning.identity.model.UserVm;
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
    EmailChangeStore emailChangeStore;
    VerificationCodeIssuer verificationCodeIssuer;
    ApplicationEventPublisher eventPublisher;
    LoginSessionService loginSessionService;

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
        emailChangeStore.save(student.getId(), new PendingEmailChange(currentEmailCode, newEmailCode, newEmail));
        eventPublisher.publishEvent(new EmailChangeRequestedEvent(student.getId()));
    }

    /** Logs the student out everywhere and returns a token for the device that made the change. */
    @Transactional
    public AuthenticationVm confirm(
            String currentEmail, String currentEmailCode, String newEmailCode, ClientDevice device) {
        Student student = findStudentForUpdate(currentEmail);
        PendingEmailChange change = emailChangeStore
                .find(student.getId())
                .filter(pending -> pending.currentEmailCode().equals(currentEmailCode)
                        && pending.newEmailCode().equals(newEmailCode))
                .orElseThrow(() -> new ApplicationException(ErrorCode.INVALID_CODE));
        String newEmail = change.newEmail();
        requireUnusedEmail(newEmail, student.getId());
        student.setEmail(newEmail);
        try {
            studentRepository.saveAndFlush(student);
        } catch (DataIntegrityViolationException _) {
            // Another student took the email after the check above.
            throw new ApplicationException(ErrorCode.USER_EMAIL_DUPLICATED, newEmail);
        }
        String token = loginSessionService.replaceAll(student, device);
        emailChangeStore.delete(student.getId());
        return new AuthenticationVm(token, UserVm.fromModelStudent(student));
    }

    /** Empty when the change has been confirmed or its codes have expired. */
    @Transactional(readOnly = true)
    public Optional<EmailChangeCodes> findCodes(Long studentId) {
        Student student = studentRepository
                .findById(studentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, studentId));
        return emailChangeStore
                .find(studentId)
                .map(change -> new EmailChangeCodes(
                        new StudentSecret(student.getEmail(), change.currentEmailCode(), student.getLanguage()),
                        new StudentSecret(change.newEmail(), change.newEmailCode(), student.getLanguage())));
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
