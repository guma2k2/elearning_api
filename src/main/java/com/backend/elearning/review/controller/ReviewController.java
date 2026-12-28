package com.backend.elearning.review.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.review.model.PageableDataReview;
import com.backend.elearning.review.model.PublicReviewVM;
import com.backend.elearning.review.model.ReviewGetListVM;
import com.backend.elearning.review.model.ReviewPostVM;
import com.backend.elearning.review.model.ReviewPutVM;
import com.backend.elearning.review.model.ReviewStatus;
import com.backend.elearning.review.model.ReviewStatusPostVM;
import com.backend.elearning.review.model.ReviewVM;
import com.backend.elearning.review.service.ReviewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PostMapping("/reviews")
    public ResponseEntity<ApiResponse<ReviewVM>> createReview(@Valid @RequestBody ReviewPostVM reviewPostVM) {
        ReviewVM review = reviewService.createReviewForProduct(reviewPostVM);
        return ResponseEntity.ok(ApiResponse.success(review));
    }

    @PutMapping("/reviews/{id}")
    public ResponseEntity<ApiResponse<ReviewVM>> updateReview(
            @Valid @RequestBody ReviewPutVM reviewPutVM, @PathVariable("id") Long reviewId) {
        ReviewVM updatedReview = reviewService.updateReview(reviewPutVM, reviewId);
        return ResponseEntity.ok(ApiResponse.success(updatedReview));
    }

    @GetMapping("/admin/reviews/paging")
    public ResponseEntity<ApiResponse<PageResponse<ReviewGetListVM>>> getPageableCategory(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) ReviewStatus status) {

        PageResponse<ReviewGetListVM> pageableReviews =
                reviewService.getPageableReviews(pageNum, pageSize, keyword, status);
        return ResponseEntity.ok(ApiResponse.success(pageableReviews));
    }

    @PutMapping("/admin/reviews/{id}/status")
    public ResponseEntity<ApiResponse<Void>> updateReview(
            @Valid @RequestBody ReviewStatusPostVM reviewStatusPostVM, @PathVariable("id") Long reviewId) {
        reviewService.updateStatusReview(reviewStatusPostVM, reviewId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @GetMapping("/reviews/search/{courseId}")
    public ResponseEntity<ApiResponse<PageableDataReview<PublicReviewVM>>> getByBaseProductId(
            @PathVariable("courseId") Long courseId,
            @RequestParam(
                            value = "pageNum",
                            defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER,
                            required = false)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(
                            value = "pageSize",
                            defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE_REVIEW,
                            required = false)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize,
            @RequestParam(value = "ratingStar", required = false) Integer ratingStar,
            @RequestParam(
                            value = "sortDir",
                            defaultValue = Constants.PageableConstant.DEFAULT_SORT_DIR,
                            required = false)
                    String sortDir) {
        return ResponseEntity.ok(
                ApiResponse.success(reviewService.getByMultiQuery(courseId, pageNum, pageSize, ratingStar, sortDir)));
    }
}
