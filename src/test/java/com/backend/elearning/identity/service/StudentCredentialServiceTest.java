package com.backend.elearning.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.identity.api.VerificationCodeRequestedEvent;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.internal.VerificationCodeIssuer;
import com.backend.elearning.identity.internal.VerificationCodeStore;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.StudentSecret;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class StudentCredentialServiceTest {

    private static final String EMAIL = "student@example.com";

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private VerificationCodeStore verificationCodeStore;

    @Mock
    private LoginSessionService loginSessionService;

    @Mock
    private PasswordPolicyService passwordPolicyService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    @Test
    void generatedPasswordIsSavedOnlyInEncryptedForm() {
        Student student = Student.builder().id(7L).email(EMAIL).build();
        when(studentRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(student));

        when(passwordPolicyService.generate()).thenReturn("generated-secret");

        StudentSecret secret = service().generatePassword(7L);

        assertThat(secret.value()).isEqualTo("generated-secret");
        assertThat(student.getPassword()).isNotEqualTo(secret.value());
        assertThat(passwordEncoder.matches(secret.value(), student.getPassword()))
                .isTrue();
        assertThat(secret.toString()).doesNotContain(secret.value());
        verify(studentRepository).save(student);
        verifyNoInteractions(loginSessionService);
    }

    @Test
    void usedOrExpiredCodeIsNotReturned() {
        when(studentRepository.findById(7L))
                .thenReturn(Optional.of(Student.builder().id(7L).email(EMAIL).build()));
        when(verificationCodeStore.find(7L)).thenReturn(Optional.empty());

        assertThat(service().findVerificationCode(7L)).isEmpty();
    }

    @Test
    void issuedCodeIsSavedAndAnnouncedWithoutTheCode() {
        Student student = Student.builder().email(EMAIL).build();
        when(studentRepository.save(student)).thenAnswer(call -> {
            student.setId(7L);
            return student;
        });
        when(studentRepository.findById(7L)).thenReturn(Optional.of(student));

        new VerificationCodeIssuer(studentRepository, verificationCodeStore, eventPublisher).issue(student);

        ArgumentCaptor<String> code = ArgumentCaptor.captor();
        verify(verificationCodeStore).save(eq(7L), code.capture());
        assertThat(code.getValue()).matches("[1-9][0-9]{5}");
        when(verificationCodeStore.find(7L)).thenReturn(Optional.of(code.getValue()));
        assertThat(service().findVerificationCode(7L))
                .contains(new StudentSecret(EMAIL, code.getValue(), Locale.ENGLISH));
        verify(eventPublisher).publishEvent(new VerificationCodeRequestedEvent(7L));
    }

    private StudentCredentialService service() {
        return new StudentCredentialService(
                studentRepository, verificationCodeStore, passwordEncoder, loginSessionService, passwordPolicyService);
    }
}
