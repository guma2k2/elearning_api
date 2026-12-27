package com.backend.elearning.learning.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.learning.model.LearningLecturePostVM;
import com.backend.elearning.learning.model.LectureProgressVM;
import com.backend.elearning.learning.service.LearningLectureService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class LearningLectureController {

    private final LearningLectureService learningLectureService;

    public LearningLectureController(LearningLectureService learningLectureService) {
        this.learningLectureService = learningLectureService;
    }

    @PostMapping("/learning-lectures")
    public ResponseEntity<ApiResponse<LectureProgressVM>> save(
            @Valid @RequestBody LearningLecturePostVM learningLecturePostVM) {
        return ResponseEntity.ok(ApiResponse.success(learningLectureService.save(learningLecturePostVM)));
    }
}
