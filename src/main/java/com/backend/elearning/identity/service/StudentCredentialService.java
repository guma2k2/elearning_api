package com.backend.elearning.identity.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.StudentSecret;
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
    PasswordEncoder passwordEncoder;

    /** Empty when the code has already been used. */
    @Transactional(readOnly = true)
    public Optional<StudentSecret> findVerificationCode(Long studentId) {
        Student student = findStudent(studentId);
        return Optional.ofNullable(student.getVerificationCode())
                .map(code -> new StudentSecret(student.getEmail(), code));
    }

    @Transactional
    public StudentSecret generatePassword(Long studentId) {
        Student student = findStudent(studentId);
        String password = secureRandom
                .ints(PASSWORD_LENGTH, 0, PASSWORD_CHARACTERS.length())
                .mapToObj(index -> String.valueOf(PASSWORD_CHARACTERS.charAt(index)))
                .collect(Collectors.joining());
        student.setPassword(passwordEncoder.encode(password));
        studentRepository.save(student);
        return new StudentSecret(student.getEmail(), password);
    }

    private Student findStudent(Long studentId) {
        return studentRepository
                .findById(studentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, studentId));
    }
}
