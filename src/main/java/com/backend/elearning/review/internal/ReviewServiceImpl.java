package com.backend.elearning.review.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.UtcClock;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.review.model.PageableDataReview;
import com.backend.elearning.review.model.PublicReviewVM;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewGetListVM;
import com.backend.elearning.review.model.ReviewPostVM;
import com.backend.elearning.review.model.ReviewPutVM;
import com.backend.elearning.review.model.ReviewStatus;
import com.backend.elearning.review.model.ReviewStatusPostVM;
import com.backend.elearning.review.model.ReviewVM;
import com.backend.elearning.review.service.ReviewService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewServiceImpl implements ReviewService {

    private final ReviewRepository reviewRepository;
    private final StudentService studentService;
    private final CourseService courseService;
    private final EnrollmentLookup enrollmentLookup;

    private static final int fiveStar = 5;
    private static final int fourStar = 4;
    private static final int threeStar = 3;
    private static final int twoStar = 2;
    private static final int oneStar = 1;
    private static final String sortField = "createdAt";
    private static final String ID_FIELD = "id";
    private static final Sort LAST_UPDATED_FIRST =
            Sort.by("updatedAt", ID_FIELD).descending();

    public ReviewServiceImpl(
            ReviewRepository reviewRepository,
            StudentService studentService,
            CourseService courseService,
            EnrollmentLookup enrollmentLookup) {
        this.reviewRepository = reviewRepository;
        this.studentService = studentService;
        this.courseService = courseService;
        this.enrollmentLookup = enrollmentLookup;
    }

    @Override
    @Transactional
    public ReviewVM createReviewForProduct(ReviewPostVM reviewPost) {
        Course course = courseService
                .findEntityById(reviewPost.courseId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, reviewPost.courseId()));
        enrollmentLookup.requireEnrolled(course.getId());
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Student student = studentService.findEntityByEmail(email).orElseThrow();
        if (reviewRepository.existsByStudentIdAndCourseId(student.getId(), course.getId())) {
            throw new ApplicationException(ErrorCode.REVIEW_ALREADY_EXISTS, course.getId());
        }
        Review review = Review.builder()
                .student(student)
                .status(ReviewStatus.UNDER_REVIEW)
                .course(course)
                .content(reviewPost.content())
                .ratingStar(reviewPost.ratingStar())
                .build();

        try {
            return ReviewVM.fromModel(reviewRepository.saveAndFlush(review));
        } catch (DataIntegrityViolationException _) {
            // Another request created a review after the check above.
            throw new ApplicationException(ErrorCode.REVIEW_ALREADY_EXISTS, course.getId());
        }
    }

    @Override
    public PageableDataReview<PublicReviewVM> getByMultiQuery(
            Long courseId, Integer pageNum, int pageSize, Integer ratingStar, String sortDir) {
        // Many reviews have the same time, so the id gives them a fixed order across pages.
        Sort sort = Sort.by(sortField, ID_FIELD);
        sort = sortDir.equals("desc") ? sort.descending() : sort.ascending();
        Pageable pageable = PageRequest.of(pageNum, pageSize, sort);

        long ratingFiveStarCount = reviewRepository.countByRatingAndCourse(fiveStar, courseId);
        long ratingFourStarCount = reviewRepository.countByRatingAndCourse(fourStar, courseId);
        long ratingThreeStarCount = reviewRepository.countByRatingAndCourse(threeStar, courseId);
        long ratingTwoStarCount = reviewRepository.countByRatingAndCourse(twoStar, courseId);
        long ratingOneStarCount = reviewRepository.countByRatingAndCourse(oneStar, courseId);
        long sum = ratingOneStarCount
                + ratingTwoStarCount
                + ratingThreeStarCount
                + ratingFourStarCount
                + ratingFiveStarCount;

        int percentFiveStar = (int) (sum != 0 ? (ratingFiveStarCount * 100 / sum) : 0);
        int percentFourStar = (int) (sum != 0 ? ratingFourStarCount * 100 / sum : 0);
        int percentThreeStar = (int) (sum != 0 ? ratingThreeStarCount * 100 / sum : 0);
        int percentTwoStar = (int) (sum != 0 ? ratingTwoStarCount * 100 / sum : 0);
        int percentOneStar = ratingOneStarCount != 0
                ? 100 - percentFiveStar - percentFourStar - percentThreeStar - percentTwoStar
                : 0;

        Page<Review> reviewPage = null;
        if (ratingStar != null) {
            reviewPage = reviewRepository.findByRatingStarAndCourseId(ratingStar, courseId, pageable);
        } else {
            reviewPage = reviewRepository.findByCourseId(courseId, pageable);
        }
        List<Review> reviews = reviewPage.getContent();

        List<PublicReviewVM> reviewFilterVMS =
                reviews.stream().map(PublicReviewVM::fromModel).toList();

        return new PageableDataReview<>(
                pageNum,
                pageSize,
                reviewPage.getTotalPages(),
                reviewPage.getTotalElements(),
                reviewFilterVMS,
                percentFiveStar,
                percentFourStar,
                percentThreeStar,
                percentTwoStar,
                percentOneStar);
    }

    @Override
    @Transactional
    public ReviewVM updateReview(ReviewPutVM reviewPutVM, Long reviewId) {
        Review review = findForUpdate(reviewId);
        SecurityUtils.requireCurrentUser(review.getStudent().getEmail());
        enrollmentLookup.requireEnrolled(review.getCourse().getId());
        review.setRatingStar(reviewPutVM.ratingStar());
        review.setContent(reviewPutVM.content());
        review.setUpdatedAt(UtcClock.read());
        if (review.getStatus() == ReviewStatus.PUBLISHED) {
            review.setStatus(ReviewStatus.UNDER_REVIEW);
        }
        Review updatedReview = reviewRepository.save(review);
        return ReviewVM.fromModel(updatedReview);
    }

    @Override
    public List<Review> findByCourseId(Long courseId) {
        return reviewRepository.findByCourseId(courseId);
    }

    @Override
    public PageResponse<ReviewGetListVM> getPageableReviews(
            int pageNum, int pageSize, String keyword, ReviewStatus status) {
        List<ReviewGetListVM> reviewVMS = new ArrayList<>();
        Pageable pageable = PageRequest.of(pageNum, pageSize, LAST_UPDATED_FIRST);
        Specification<Review> spec = Specification.unrestricted();

        if (keyword != null && !keyword.isEmpty()) {
            spec = spec.and(ReviewSpecifications.contentContains(keyword));
        }

        if (status != null) {
            spec = spec.and(ReviewSpecifications.hasStatus(status));
        }
        Page<Review> reviewPage = reviewRepository.findAll(spec, pageable);
        List<Review> reviews = reviewPage.getContent();
        for (Review review : reviews) {
            reviewVMS.add(ReviewGetListVM.fromModel(review));
        }
        return new PageResponse<>(
                pageNum, pageSize, reviewPage.getTotalPages(), reviewPage.getTotalElements(), reviewVMS);
    }

    @Override
    @Transactional
    public void updateStatusReview(ReviewStatusPostVM statusPostVM, Long reviewId) {
        Review review = findForUpdate(reviewId);
        boolean resubmittingOwnReview = statusPostVM.status() == ReviewStatus.UNDER_REVIEW
                && review.getStudent().getEmail().equals(SecurityUtils.currentUserEmail());
        if (!SecurityUtils.currentUserHasAuthority(ERole.ROLE_ADMIN.name())) {
            if (!resubmittingOwnReview) {
                throw new ApplicationException(ErrorCode.UNAUTHORIZED);
            }
            enrollmentLookup.requireEnrolled(review.getCourse().getId());
        }
        if (statusPostVM.status() == ReviewStatus.UNPUBLISHED) {
            review.setReasonRefused(statusPostVM.reason());
        } else if (statusPostVM.status() == ReviewStatus.PUBLISHED) {
            review.setReasonRefused(null);
        }
        review.setStatus(statusPostVM.status());
        reviewRepository.saveAndFlush(review);
    }

    /** Locked, so an edit and a change of the status cannot overwrite each other. */
    private Review findForUpdate(Long reviewId) {
        return reviewRepository
                .findByIdForUpdate(reviewId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.REVIEW_NOT_FOUND, reviewId));
    }

    @Override
    public Optional<Review> findByStudentAndCourse(String email, Long courseId) {
        return reviewRepository.findFirstByStudentEmailAndCourseIdOrderByCreatedAtDescIdDesc(email, courseId);
    }

    @Override
    public long findTotalReviews(String email) {
        return reviewRepository.findTotalReviews(email);
    }
}
