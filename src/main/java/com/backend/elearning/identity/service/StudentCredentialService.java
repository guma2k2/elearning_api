package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.VerificationCodeStore;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.StudentSecret;
import com.backend.elearning.identity.model.UserVm;
import java.security.SecureRandom;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StudentCredentialService {

    // Without characters that look alike, such as 0 and O.
    static final String PASSWORD_CHARACTERS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    static final int PASSWORD_LENGTH = 16;

    SecureRandom secureRandom = new SecureRandom();
    StudentRepository studentRepository;
    VerificationCodeStore verificationCodeStore;
    PasswordEncoder passwordEncoder;
    LoginSessionService loginSessionService;

    /** Empty when the code has been used or has expired. */
    @Transactional(readOnly = true)
    public Optional<StudentSecret> findVerificationCode(Long studentId) {
        Student student = findStudent(studentId);
        return verificationCodeStore.find(studentId).map(code -> new StudentSecret(student.getEmail(), code));
    }

    @Transactional
    public StudentSecret generatePassword(Long studentId) {
        Student student = studentRepository
                .findByIdForUpdate(studentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, studentId));
        String password = secureRandom
                .ints(PASSWORD_LENGTH, 0, PASSWORD_CHARACTERS.length())
                .mapToObj(index -> String.valueOf(PASSWORD_CHARACTERS.charAt(index)))
                .collect(Collectors.joining());
        student.setPassword(passwordEncoder.encode(password));
        studentRepository.save(student);
        return new StudentSecret(student.getEmail(), password);
    }

    /** Logs the student out everywhere and returns a token for the device that made the change. */
    @Transactional
    public AuthenticationVm changePassword(
            String email, String currentPassword, String newPassword, ClientDevice device) {
        Student student = studentRepository
                .findByEmailForUpdate(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.UNAUTHORIZED));
        if (!passwordEncoder.matches(currentPassword, student.getPassword())) {
            throw new ApplicationException(ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }
        replacePassword(student, newPassword);
        return new AuthenticationVm(loginSessionService.replaceAll(student, device), UserVm.fromModelStudent(student));
    }

    @Transactional
    public void resetPassword(String email, String newPassword) {
        Student student = studentRepository
                .findByEmailForUpdate(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, email));
        replacePassword(student, newPassword);
        loginSessionService.endAllOfStudent(student.getId());
    }

    private void replacePassword(Student student, String newPassword) {
        student.setPassword(passwordEncoder.encode(newPassword));
        studentRepository.save(student);
    }

    private Student findStudent(Long studentId) {
        return studentRepository
                .findById(studentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, studentId));
    }
}
