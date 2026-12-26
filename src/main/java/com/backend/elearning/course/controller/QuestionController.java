package com.backend.elearning.course.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.course.model.QuestionPostVM;
import com.backend.elearning.course.model.QuestionVM;
import com.backend.elearning.course.service.QuestionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class QuestionController {
    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }

    @PostMapping("/admin/questions")
    public ResponseEntity<ApiResponse<QuestionVM>> createQuestion(@Valid @RequestBody QuestionPostVM questionPostVM) {
        QuestionVM questionVM = questionService.create(questionPostVM);
        return ResponseEntity.ok(ApiResponse.success(questionVM));
    }

    @PutMapping("/admin/questions/{id}")
    public ResponseEntity<ApiResponse<QuestionVM>> updateQuestion(
            @Valid @RequestBody QuestionPostVM questionPostVM, @PathVariable("id") Long questionId) {
        QuestionVM questionVM = questionService.update(questionPostVM, questionId);
        return ResponseEntity.ok(ApiResponse.success(questionVM));
    }

    @DeleteMapping("/admin/questions/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteQuestion(@PathVariable("id") Long questionId) {
        questionService.delete(questionId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @DeleteMapping("/admin/questions/{questionId}/answers/{answerId}")
    public ResponseEntity<ApiResponse<Void>> deleteAnswer(
            @PathVariable("questionId") Long questionId, @PathVariable("answerId") Long answerId) {
        questionService.deleteAnswer(questionId, answerId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @GetMapping("/admin/questions/{id}")
    public ResponseEntity<ApiResponse<QuestionVM>> getQuestionById(@PathVariable("id") Long questionId) {
        QuestionVM questionVM = questionService.getById(questionId);
        return ResponseEntity.ok(ApiResponse.success(questionVM));
    }
}
