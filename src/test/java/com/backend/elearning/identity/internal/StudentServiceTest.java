package com.backend.elearning.identity.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.StudentPutVM;
import com.backend.elearning.identity.service.LoginSessionService;
import com.backend.elearning.identity.service.StudentService;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
public class StudentServiceTest {

    private static final String CURRENT_EMAIL = "current@example.com";

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private LoginSessionService loginSessionService;

    private StudentService studentService;

    @BeforeEach
    void beforeEach() {
        studentService = new StudentServiceImpl(studentRepository, loginSessionService);
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(CURRENT_EMAIL, null, ERole.ROLE_STUDENT.name()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRejectUpdate_whenProfileBelongsToAnotherStudent() {
        Student victim = Student.builder()
                .id(2L)
                .email("victim@example.com")
                .firstName("Victim")
                .build();
        when(studentRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(victim));

        ApplicationException ex = assertThrows(
                ApplicationException.class, () -> studentService.updateProfileStudent(profile(2L, "photo.png")));

        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
        assertEquals("Victim", victim.getFirstName());
        verify(studentRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectUpdateLikeAnotherStudentsProfile_whenIdIsUnknown() {
        when(studentRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        ApplicationException ex = assertThrows(
                ApplicationException.class, () -> studentService.updateProfileStudent(profile(999L, "photo.png")));

        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
        assertEquals(ErrorCode.UNAUTHORIZED.getMessage(), ex.getMessage());
    }

    @ParameterizedTest
    @CsvSource({"current@example.com,", "new@example.com,", "'',", ",password", ",''"})
    void shouldRejectUpdate_whenEmailOrPasswordIsSent(String email, String password) {
        StudentPutVM request =
                new StudentPutVM(1L, email, "John", "Doe", password, "MALE", "photo.png", 1, 1, 1990, null, null);

        ApplicationException ex =
                assertThrows(ApplicationException.class, () -> studentService.updateProfileStudent(request));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verifyNoInteractions(studentRepository);
    }

    @Test
    void shouldUpdateOwnProfileOnly_whenValidStudentPutVMProvided() {
        Student student = Student.builder()
                .email(CURRENT_EMAIL)
                .password("existing_password")
                .build();
        when(studentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(student));

        studentService.updateProfileStudent(profile(1L, "photo.png"));

        assertEquals("John", student.getFirstName());
        assertEquals("Doe", student.getLastName());
        assertEquals(EGender.MALE, student.getGender());
        assertEquals(LocalDate.of(1990, 1, 1), student.getDateOfBirth());
        assertEquals("photo.png", student.getPhoto());
        assertEquals(CURRENT_EMAIL, student.getEmail());
        assertEquals("existing_password", student.getPassword());
        verify(studentRepository).saveAndFlush(student);
    }

    @Test
    void shouldNotUpdatePhoto_whenPhotoIsEmptyOrNull() {
        Student student = Student.builder()
                .email(CURRENT_EMAIL)
                .photo("existing_photo.png")
                .build();
        when(studentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(student));

        studentService.updateProfileStudent(profile(1L, ""));

        assertEquals("existing_photo.png", student.getPhoto());
        verify(studentRepository).saveAndFlush(student);
    }

    private StudentPutVM profile(Long id, String photo) {
        return new StudentPutVM(id, null, "John", "Doe", null, "MALE", photo, 1, 1, 1990, null, null);
    }
}
