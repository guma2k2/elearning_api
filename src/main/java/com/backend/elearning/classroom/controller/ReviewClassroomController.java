package com.backend.elearning.classroom.controller;
import com.backend.elearning.classroom.model.ReviewClassroomPostVM;
import com.backend.elearning.classroom.model.ReviewClassroomVM;
import com.backend.elearning.classroom.service.ReviewClassroomService;
import com.backend.elearning.common.response.ApiResponse;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ReviewClassroomController {

    private final ReviewClassroomService reviewClassroomService ;

    public ReviewClassroomController(ReviewClassroomService reviewClassroomService) {
        this.reviewClassroomService = reviewClassroomService;
    }

    @PostMapping("/review-classrooms")
    public ResponseEntity<ApiResponse<ReviewClassroomVM>> createReview(@Valid @RequestBody ReviewClassroomPostVM reviewPostVM){
        ReviewClassroomVM review = reviewClassroomService.create(reviewPostVM);
        return ResponseEntity.ok(ApiResponse.success(review));
    }


    @PutMapping("/review-classrooms/{id}")
    public ResponseEntity<ApiResponse<ReviewClassroomVM>> updateReview(@Valid @RequestBody ReviewClassroomPostVM reviewPostVM, @PathVariable("id") Long reviewId){
        ReviewClassroomVM updatedReview = reviewClassroomService.updateReview(reviewPostVM, reviewId);
        return ResponseEntity.ok(ApiResponse.success(updatedReview));
    }

    @GetMapping("/review-classrooms/classroom/{classroomId}")
    public ResponseEntity<ApiResponse<List<ReviewClassroomVM>>> getByClassroomId(@PathVariable("classroomId") Long classroomId){
        List<ReviewClassroomVM> reviewClassroomVMS = reviewClassroomService.findByClassroomId(classroomId);
        return ResponseEntity.ok(ApiResponse.success(reviewClassroomVMS));
    }
    @GetMapping("/review-classrooms/student")
    public ResponseEntity<ApiResponse<ReviewClassroomVM>> getByStudent(){
        ReviewClassroomVM review = reviewClassroomService.getByStudent();
        return ResponseEntity.ok(ApiResponse.success(review));
    }
}
