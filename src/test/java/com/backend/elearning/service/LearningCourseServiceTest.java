package com.backend.elearning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.internal.LearningCourseRepository;
import com.backend.elearning.learning.internal.LearningCourseServiceImpl;
import com.backend.elearning.learning.model.LearningCourse;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class LearningCourseServiceTest {

    private static final String EMAIL = "student@example.com";

    @Mock
    private LearningCourseRepository learningCourseRepository;

    @Mock
    private StudentService studentService;

    @Mock
    private CourseService courseService;

    @InjectMocks
    private LearningCourseServiceImpl learningCourseService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(EMAIL, null, "ROLE_STUDENT"));
        when(learningCourseRepository.findByStudentAndCourse(EMAIL, 1L)).thenReturn(Optional.empty());
        when(studentService.findEntityByEmail(EMAIL)).thenReturn(Optional.of(new Student()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void enrollsStudent_whenCourseIsFree() {
        when(courseService.findEntityById(1L))
                .thenReturn(Optional.of(Course.builder().id(1L).free(true).build()));

        learningCourseService.createLearningCourseForStudent(1L);

        verify(learningCourseRepository).save(any(LearningCourse.class));
    }

    @Test
    void rejectsEnrollment_whenCourseIsPaid() {
        when(courseService.findEntityById(1L))
                .thenReturn(Optional.of(
                        Course.builder().id(1L).free(false).price(100L).build()));

        assertThatThrownBy(() -> learningCourseService.createLearningCourseForStudent(1L))
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_NOT_FREE));
        verify(learningCourseRepository, never()).save(any());
    }
}
