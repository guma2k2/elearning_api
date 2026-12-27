package com.backend.elearning.review.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.review.model.PageableDataReview;
import com.backend.elearning.review.model.PublicReviewVM;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewGetListVM;
import com.backend.elearning.review.model.ReviewPostVM;
import com.backend.elearning.review.model.ReviewPutVM;
import com.backend.elearning.review.model.ReviewStatus;
import com.backend.elearning.review.model.ReviewStatusPostVM;
import com.backend.elearning.review.model.ReviewVM;
import java.util.List;
import java.util.Optional;

public interface ReviewService {

    ReviewVM createReviewForProduct(ReviewPostVM reviewPost);

    ReviewVM updateReview(ReviewPutVM reviewPutVM, Long reviewId);

    PageableDataReview<PublicReviewVM> getByMultiQuery(
            Long courseId, Integer pageNum, int pageSize, Integer ratingStar, String sortDir);

    List<Review> findByCourseId(Long courseId);

    PageResponse<ReviewGetListVM> getPageableReviews(int pageNum, int pageSize, String keyword, ReviewStatus status);

    void updateStatusReview(ReviewStatusPostVM statusPostVM, Long reviewId);

    /** The student's newest review of the course, whatever its status. */
    Optional<Review> findByStudentAndCourse(String email, Long courseId);

    /** Only approved reviews. */
    long findTotalReviews(String email);
}
