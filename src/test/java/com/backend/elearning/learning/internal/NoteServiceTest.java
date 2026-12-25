package com.backend.elearning.learning.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.model.Note;
import com.backend.elearning.learning.model.NotePostVM;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class NoteServiceTest {

    private static final String OWNER = "owner@example.com";
    private static final String OTHER = "other@example.com";

    @Mock
    private LectureService lectureService;

    @Mock
    private StudentService studentService;

    @Mock
    private NoteRepository noteRepository;

    @Mock
    private EnrollmentLookup enrollmentLookup;

    @InjectMocks
    private NoteServiceImpl noteService;

    private final Note note = Note.builder()
            .id(1L)
            .content("original")
            .lecture(Lecture.builder()
                    .id(1L)
                    .section(Section.builder()
                            .course(Course.builder().id(1L).build())
                            .build())
                    .build())
            .student(Student.builder().email(OWNER).build())
            .build();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void update_shouldChangeOwnNote() {
        when(noteRepository.findByIdCustom(1L)).thenReturn(Optional.of(note));
        when(noteRepository.saveAndFlush(note)).thenReturn(note);
        authenticateAs(OWNER, ERole.ROLE_STUDENT);

        noteService.update(new NotePostVM(1L, "changed", 5, 1L));

        assertThat(note.getContent()).isEqualTo("changed");
    }

    @Test
    void update_shouldRejectAnotherStudentsNote() {
        when(noteRepository.findByIdCustom(1L)).thenReturn(Optional.of(note));
        authenticateAs(OTHER, ERole.ROLE_STUDENT);

        assertUnauthorized(() -> noteService.update(new NotePostVM(1L, "changed", 5, 1L)));

        assertThat(note.getContent()).isEqualTo("original");
    }

    @Test
    void delete_shouldRemoveOwnNote() {
        when(noteRepository.findById(1L)).thenReturn(Optional.of(note));
        authenticateAs(OWNER, ERole.ROLE_STUDENT);

        noteService.delete(1L);

        verify(noteRepository).delete(note);
    }

    @Test
    void delete_shouldRejectAnotherStudentsNote() {
        when(noteRepository.findById(1L)).thenReturn(Optional.of(note));
        authenticateAs(OTHER, ERole.ROLE_STUDENT);

        assertUnauthorized(() -> noteService.delete(1L));

        verify(noteRepository, never()).delete(any(Note.class));
    }

    private static void authenticateAs(String email, ERole role) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, null, role.name()));
    }

    private static void assertUnauthorized(ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }
}
