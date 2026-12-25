package com.backend.elearning.learning.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.internal.LearningLectureRepository;
import com.backend.elearning.learning.model.LearningLecture;
import com.backend.elearning.learning.model.LearningLecturePostVM;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
public class LearningLectureServiceTest {

    @Mock
    private StudentService studentService;

    @Mock
    private LectureService lectureService;

    @Mock
    private LearningLectureRepository learningLectureRepository;

    @Mock
    private EnrollmentLookup enrollmentLookup;

    private LearningLectureService learningLectureService;

    @Mock
    private SecurityContext securityContext;

    @Mock
    private Authentication authentication;

    @BeforeEach
    public void beforeEach() {
        learningLectureService =
                new LearningLectureService(learningLectureRepository, lectureService, studentService, enrollmentLookup);
        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testCreateLearningLecture_Success() {
        // Given
        String email = "test@example.com";
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);

        LearningLecturePostVM learningLecturePostVM = new LearningLecturePostVM(1L, 120, true);
        Lecture lecture = lectureInCourse();
        Student student = new Student(); // Replace with actual creation logic

        when(lectureService.findEntityById(learningLecturePostVM.lectureId())).thenReturn(Optional.of(lecture));
        when(studentService.findEntityByEmail(email)).thenReturn(Optional.of(student));

        // When
        learningLectureService.create(learningLecturePostVM);

        // Then
        verify(learningLectureRepository).save(Mockito.any(LearningLecture.class));
    }

    private static Lecture lectureInCourse() {
        Section section =
                Section.builder().course(Course.builder().id(1L).build()).build();
        return Lecture.builder().section(section).build();
    }

    @Test
    public void testCreateLearningLecture_LectureNotFound() {
        String email = "test@example.com";
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
        // Given
        LearningLecturePostVM learningLecturePostVM = new LearningLecturePostVM(1L, 120, true);
        when(lectureService.findEntityById(learningLecturePostVM.lectureId())).thenReturn(Optional.empty());

        // When & Then
        assertThrows(ApplicationException.class, () -> {
            learningLectureService.create(learningLecturePostVM);
        });
    }

    @Test
    public void testCreateLearningLecture_StudentNotFound() {
        // Given
        String email = "test@example.com";
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);

        LearningLecturePostVM learningLecturePostVM = new LearningLecturePostVM(1L, 120, true);
        Lecture lecture = lectureInCourse();

        when(lectureService.findEntityById(learningLecturePostVM.lectureId())).thenReturn(Optional.of(lecture));
        when(studentService.findEntityByEmail(email)).thenReturn(Optional.empty());

        // When & Then
        assertThrows(ApplicationException.class, () -> {
            learningLectureService.create(learningLecturePostVM);
        });
    }
}
