package com.backend.elearning.discussion.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.course.service.SectionService;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.QuestionLecturePostVM;
import com.backend.elearning.discussion.model.QuestionLectureRepo;
import com.backend.elearning.discussion.model.StudentAnswer;
import com.backend.elearning.discussion.model.StudentAnswerPostVM;
import com.backend.elearning.discussion.model.StudentAnswerRepo;
import com.backend.elearning.discussion.model.UserAnswer;
import com.backend.elearning.discussion.model.UserAnswerPostVM;
import com.backend.elearning.discussion.model.UserAnswerRepo;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.identity.service.UserService;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class DiscussionOwnershipTest {

    private static final String OWNER = "owner@example.com";
    private static final String OTHER = "other@example.com";
    private static final Section COURSE_SECTION = Section.builder()
            .id(1L)
            .course(Course.builder()
                    .id(1L)
                    .user(User.builder().email(OWNER).build())
                    .build())
            .build();
    private static final QuestionLecture QUESTION = QuestionLecture.builder()
            .lecture(Lecture.builder().section(COURSE_SECTION).build())
            .build();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    class Questions {

        @Mock
        private QuestionLectureRepo repo;

        @Mock
        private StudentService studentService;

        @Mock
        private LectureService lectureService;

        @Mock
        private UserAnswerRepo userAnswerRepo;

        @Mock
        private StudentAnswerRepo studentAnswerRepo;

        @Mock
        private CourseService courseService;

        @Mock
        private SectionService sectionService;

        @Mock
        private EnrollmentLookup enrollmentLookup;

        @InjectMocks
        private QuestionLectureServiceImpl service;

        private final QuestionLecture entity = QuestionLecture.builder()
                .id(1L)
                .title("original")
                .student(Student.builder().email(OWNER).build())
                .lecture(Lecture.builder().id(1L).section(COURSE_SECTION).build())
                .studentAnswers(List.of())
                .userAnswers(List.of())
                .build();

        @Test
        void update_shouldChangeOwnQuestionLecture() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));
            when(repo.saveAndFlush(entity)).thenReturn(entity);
            authenticateAs(OWNER, ERole.ROLE_STUDENT);

            service.update(new QuestionLecturePostVM("changed", "", 1L), 1L);

            assertThat(entity.getTitle()).isEqualTo("changed");
        }

        @Test
        void update_shouldRejectEveryoneElse() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));

            authenticateAs(OTHER, ERole.ROLE_STUDENT);
            assertUnauthorized(() -> service.update(new QuestionLecturePostVM("changed", "", 1L), 1L));
            authenticateAs(OTHER, ERole.ROLE_ADMIN);
            assertUnauthorized(() -> service.update(new QuestionLecturePostVM("changed", "", 1L), 1L));

            assertThat(entity.getTitle()).isEqualTo("original");
        }

        @Test
        void delete_shouldRejectAnotherNonAdmin() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));
            authenticateAs(OTHER, ERole.ROLE_STUDENT);

            assertUnauthorized(() -> service.delete(1L));

            verify(repo, never()).delete(any(QuestionLecture.class));
            verify(repo, never()).deleteById(any());
        }

        @Test
        void delete_shouldAllowOwnerAndAdmin() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));

            authenticateAs(OWNER, ERole.ROLE_STUDENT);
            service.delete(1L);
            authenticateAs(OTHER, ERole.ROLE_ADMIN);
            service.delete(1L);

            verify(repo, times(2)).deleteById(1L);
        }
    }

    @Nested
    class StudentAnswers {

        @Mock
        private StudentAnswerRepo repo;

        @Mock
        private StudentService studentService;

        @Mock
        private QuestionLectureRepo questionLectureRepo;

        @Mock
        private EnrollmentLookup enrollmentLookup;

        @InjectMocks
        private StudentAnswerServiceImpl service;

        private final StudentAnswer entity = StudentAnswer.builder()
                .id(1L)
                .content("original")
                .questionLecture(QUESTION)
                .student(Student.builder().email(OWNER).build())
                .build();

        @Test
        void update_shouldChangeOwnStudentAnswer() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));
            when(repo.saveAndFlush(entity)).thenReturn(entity);
            authenticateAs(OWNER, ERole.ROLE_STUDENT);

            service.update(new StudentAnswerPostVM(1L, "changed", 1L), 1L);

            assertThat(entity.getContent()).isEqualTo("changed");
        }

        @Test
        void update_shouldRejectEveryoneElse() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));

            authenticateAs(OTHER, ERole.ROLE_STUDENT);
            assertUnauthorized(() -> service.update(new StudentAnswerPostVM(1L, "changed", 1L), 1L));
            authenticateAs(OTHER, ERole.ROLE_ADMIN);
            assertUnauthorized(() -> service.update(new StudentAnswerPostVM(1L, "changed", 1L), 1L));

            assertThat(entity.getContent()).isEqualTo("original");
        }

        @Test
        void delete_shouldRejectAnotherNonAdmin() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));
            authenticateAs(OTHER, ERole.ROLE_STUDENT);

            assertUnauthorized(() -> service.delete(1L));

            verify(repo, never()).delete(any(StudentAnswer.class));
            verify(repo, never()).deleteById(any());
        }

        @Test
        void delete_shouldAllowOwnerAndAdmin() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));

            authenticateAs(OWNER, ERole.ROLE_STUDENT);
            service.delete(1L);
            authenticateAs(OTHER, ERole.ROLE_ADMIN);
            service.delete(1L);

            verify(repo, times(2)).delete(entity);
        }
    }

    @Nested
    class UserAnswers {

        @Mock
        private UserAnswerRepo repo;

        @Mock
        private QuestionLectureRepo questionLectureRepo;

        @Mock
        private UserService userService;

        @InjectMocks
        private UserAnswerServiceImpl service;

        private final UserAnswer entity = UserAnswer.builder()
                .id(1L)
                .content("original")
                .questionLecture(QUESTION)
                .user(User.builder().email(OWNER).role(ERole.ROLE_INSTRUCTOR).build())
                .build();

        @Test
        void update_shouldChangeOwnUserAnswer() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));
            when(repo.saveAndFlush(entity)).thenReturn(entity);
            authenticateAs(OWNER, ERole.ROLE_INSTRUCTOR);

            service.update(new UserAnswerPostVM(1L, "changed", 1L), 1L);

            assertThat(entity.getContent()).isEqualTo("changed");
        }

        @Test
        void update_shouldRejectEveryoneElse() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));

            authenticateAs(OTHER, ERole.ROLE_INSTRUCTOR);
            assertUnauthorized(() -> service.update(new UserAnswerPostVM(1L, "changed", 1L), 1L));
            authenticateAs(OTHER, ERole.ROLE_ADMIN);
            assertUnauthorized(() -> service.update(new UserAnswerPostVM(1L, "changed", 1L), 1L));

            assertThat(entity.getContent()).isEqualTo("original");
        }

        @Test
        void delete_shouldRejectAnotherNonAdmin() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));
            authenticateAs(OTHER, ERole.ROLE_INSTRUCTOR);

            assertUnauthorized(() -> service.delete(1L));

            verify(repo, never()).delete(any(UserAnswer.class));
            verify(repo, never()).deleteById(any());
        }

        @Test
        void delete_shouldAllowOwnerAndAdmin() {
            when(repo.findById(1L)).thenReturn(Optional.of(entity));

            authenticateAs(OWNER, ERole.ROLE_INSTRUCTOR);
            service.delete(1L);
            authenticateAs(OTHER, ERole.ROLE_ADMIN);
            service.delete(1L);

            verify(repo, times(2)).delete(entity);
        }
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
