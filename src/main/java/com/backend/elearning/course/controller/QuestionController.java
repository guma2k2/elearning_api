package com.backend.elearning.course.controller;
import com.backend.elearning.course.model.QuestionPostVM;
import com.backend.elearning.course.model.QuestionVM;
import com.backend.elearning.course.service.QuestionService;
import com.backend.elearning.common.response.ApiResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class QuestionController {
    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }
    @PostMapping("/admin/questions")
    public ResponseEntity<ApiResponse<QuestionVM>> createQuestion (
            @RequestBody QuestionPostVM questionPostVM
    ) {
        QuestionVM questionVM = questionService.create(questionPostVM);
        return ResponseEntity.ok(ApiResponse.success(questionVM));
    }

    @PutMapping("/admin/questions/{id}")
    public ResponseEntity<ApiResponse<QuestionVM>> updateQuestion (
            @RequestBody QuestionPostVM questionPostVM,
            @PathVariable("id") Long questionId
    ) {
        QuestionVM questionVM = questionService.update(questionPostVM, questionId);
        return ResponseEntity.ok(ApiResponse.success(questionVM));
    }

    @GetMapping("/admin/questions/{id}")
    public ResponseEntity<ApiResponse<QuestionVM>> getQuestionById (
            @PathVariable("id") Long questionId
    ) {
        QuestionVM questionVM = questionService.getById(questionId);
        return ResponseEntity.ok(ApiResponse.success(questionVM));
    }
}
