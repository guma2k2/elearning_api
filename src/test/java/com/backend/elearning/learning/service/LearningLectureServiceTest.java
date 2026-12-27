package com.backend.elearning.learning.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.internal.LearningLectureRepository;
import com.backend.elearning.learning.model.LearningLecturePostVM;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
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
        learningLectureService = new LearningLectureService(
                learningLectureRepository, lectureService, studentService, enrollmentLookup, new VietnamClock());
        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static Lecture lectureInCourse() {
        Section section =
                Section.builder().course(Course.builder().id(1L).build()).build();
        return Lecture.builder().section(section).build();
    }

    @Test
    public void testCreateLearningLecture_LectureNotFound() {
        // Given
        LearningLecturePostVM learningLecturePostVM = new LearningLecturePostVM(1L, 120, true);
        when(lectureService.findEntityById(learningLecturePostVM.lectureId())).thenReturn(Optional.empty());

        // When & Then
        assertThrows(ApplicationException.class, () -> {
            learningLectureService.save(learningLecturePostVM);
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
            learningLectureService.save(learningLecturePostVM);
        });
    }
}
