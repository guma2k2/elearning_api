package com.backend.elearning.learning.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.learning.model.LearningQuizPostVM;
import com.backend.elearning.learning.service.LearningQuizService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class LearningQuizController {
    private final LearningQuizService learningQuizService;

    public LearningQuizController(LearningQuizService learningQuizService) {
        this.learningQuizService = learningQuizService;
    }

    @PostMapping("/learning-quizzes")
    public ResponseEntity<ApiResponse<Void>> create(@RequestBody LearningQuizPostVM learningQuizPostVM) {
        learningQuizService.create(learningQuizPostVM);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
