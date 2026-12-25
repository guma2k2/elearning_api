package com.backend.elearning.review.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewPostVM;
import com.backend.elearning.review.model.ReviewStatus;
import com.backend.elearning.review.model.ReviewStatusPostVM;
import com.backend.elearning.review.model.ReviewVM;
import com.backend.elearning.review.service.ReviewService;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
public class ReviewServiceTest {

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private StudentService studentService;

    @Mock
    private CourseService courseService;

    @Mock
    private EnrollmentLookup enrollmentLookup;

    @Mock
    private SecurityContext securityContext;

    @Mock
    private Authentication authentication;

    private ReviewService reviewService;

    @BeforeEach
    void beforeEach() {
        reviewService = new ReviewServiceImpl(reviewRepository, studentService, courseService, enrollmentLookup);
        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createReviewForProduct_shouldReturnReviewVM_whenReviewIsCreatedSuccessfully() {
        // given
        String email = "student@example.com";
        ReviewPostVM reviewPostVM = new ReviewPostVM(1L, "Great course!", 5);

        Student student = Student.builder().id(1L).email(email).build();

        Course course = Course.builder()
                .id(reviewPostVM.courseId())
                .title("Sample Course")
                .build();

        Review reviewToSave = Review.builder()
                .student(student)
                .course(course)
                .content(reviewPostVM.content())
                .ratingStar(reviewPostVM.ratingStar())
                .status(ReviewStatus.UNDER_REVIEW)
                .build();

        Review savedReview = Review.builder()
                .id(1L)
                .student(student)
                .course(course)
                .status(ReviewStatus.UNDER_REVIEW)
                .content(reviewPostVM.content())
                .ratingStar(reviewPostVM.ratingStar())
                .build();

        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
        when(studentService.findEntityByEmail(email)).thenReturn(Optional.of(student));
        when(courseService.findEntityById(reviewPostVM.courseId())).thenReturn(Optional.of(course));
        when(reviewRepository.save(Mockito.any(Review.class))).thenReturn(savedReview);

        // when
        ReviewVM result = reviewService.createReviewForProduct(reviewPostVM);

        // then
        assertEquals(savedReview.getId(), result.id());
        assertEquals(savedReview.getContent(), result.content());
        assertEquals(savedReview.getRatingStar(), result.ratingStar());
        verify(reviewRepository, times(1)).save(ArgumentMatchers.any(Review.class));
    }

    @Test
    void updateReview_shouldReturnUpdatedReviewVM_whenReviewIsUpdatedSuccessfully() {
        // given
        Long reviewId = 1L;
        ReviewPostVM reviewPostVM = new ReviewPostVM(1L, "Updated content", 4);

        Student student = Student.builder().id(1L).email("email").build();

        Course course = Course.builder()
                .id(reviewPostVM.courseId())
                .title("Sample Course")
                .build();
        Review existingReview = Review.builder()
                .id(reviewId)
                .content("Original content")
                .student(student)
                .status(ReviewStatus.UNDER_REVIEW)
                .course(course)
                .ratingStar(5)
                .build();

        Review updatedReview = Review.builder()
                .id(reviewId)
                .student(student)
                .course(course)
                .status(ReviewStatus.UNDER_REVIEW)
                .content(reviewPostVM.content())
                .ratingStar(reviewPostVM.ratingStar())
                .build();

        authenticateAs("email", ERole.ROLE_STUDENT);
        when(reviewRepository.findById(reviewId)).thenReturn(Optional.of(existingReview));
        when(reviewRepository.save(any(Review.class))).thenReturn(updatedReview);

        // when
        ReviewVM result = reviewService.updateReview(reviewPostVM, reviewId);

        // then
        assertEquals(updatedReview.getId(), result.id());
        assertEquals(updatedReview.getContent(), result.content());
        assertEquals(updatedReview.getRatingStar(), result.ratingStar());
        verify(reviewRepository, times(1)).save(any(Review.class));
    }

    @Test
    void updateReview_shouldRejectAnotherStudentsReview() {
        unpublishedReview();
        authenticateAs("other@example.com", ERole.ROLE_STUDENT);

        assertThrows(
                ApplicationException.class, () -> reviewService.updateReview(new ReviewPostVM(1L, "Changed", 1), 1L));
        verify(reviewRepository, never()).save(any(Review.class));
    }

    @Test
    void updateStatusReview_shouldAllowStudentToResubmitOwnReview() {
        Review review = unpublishedReview();
        authenticateAs("student@example.com", ERole.ROLE_STUDENT);

        reviewService.updateStatusReview(new ReviewStatusPostVM(ReviewStatus.UNDER_REVIEW, ""), 1L);

        assertEquals(ReviewStatus.UNDER_REVIEW, review.getStatus());
    }

    @Test
    void updateStatusReview_shouldRejectStudentPublishingOwnReview() {
        Review review = unpublishedReview();
        authenticateAs("student@example.com", ERole.ROLE_STUDENT);

        assertThrows(
                ApplicationException.class,
                () -> reviewService.updateStatusReview(new ReviewStatusPostVM(ReviewStatus.PUBLISHED, ""), 1L));
        assertEquals(ReviewStatus.UNPUBLISHED, review.getStatus());
    }

    @Test
    void updateStatusReview_shouldRejectStudentChangingAnotherStudentsReview() {
        unpublishedReview();
        authenticateAs("other@example.com", ERole.ROLE_STUDENT);

        assertThrows(
                ApplicationException.class,
                () -> reviewService.updateStatusReview(new ReviewStatusPostVM(ReviewStatus.UNDER_REVIEW, ""), 1L));
    }

    @Test
    void updateStatusReview_shouldAllowAdminToPublish() {
        Review review = unpublishedReview();
        authenticateAs("admin@example.com", ERole.ROLE_ADMIN);

        reviewService.updateStatusReview(new ReviewStatusPostVM(ReviewStatus.PUBLISHED, ""), 1L);

        assertEquals(ReviewStatus.PUBLISHED, review.getStatus());
    }

    private Review unpublishedReview() {
        Review review = Review.builder()
                .id(1L)
                .status(ReviewStatus.UNPUBLISHED)
                .course(Course.builder().id(1L).build())
                .student(Student.builder().email("student@example.com").build())
                .build();
        when(reviewRepository.findById(1L)).thenReturn(Optional.of(review));
        return review;
    }

    private void authenticateAs(String email, ERole role) {
        when(securityContext.getAuthentication()).thenReturn(new TestingAuthenticationToken(email, null, role.name()));
    }
}
