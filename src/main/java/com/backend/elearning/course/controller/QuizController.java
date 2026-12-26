package com.backend.elearning.course.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.course.model.QuizPostVM;
import com.backend.elearning.course.model.QuizVM;
import com.backend.elearning.course.service.QuizService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class QuizController {
    private final QuizService quizService;

    public QuizController(QuizService quizService) {
        this.quizService = quizService;
    }

    @PostMapping("/admin/quizzes")
    public ResponseEntity<ApiResponse<QuizVM>> createCourse(@Valid @RequestBody QuizPostVM quizPostVM) {
        QuizVM quizVM = quizService.create(quizPostVM);
        return ResponseEntity.ok(ApiResponse.success(quizVM));
    }

    @PutMapping("/admin/quizzes/{id}")
    public ResponseEntity<ApiResponse<QuizVM>> update(
            @Valid @RequestBody QuizPostVM quizPostVM, @PathVariable("id") Long quizId) {
        QuizVM quizVM = quizService.update(quizPostVM, quizId);
        return ResponseEntity.ok(ApiResponse.success(quizVM));
    }

    @DeleteMapping("/admin/quizzes/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteQuizById(@PathVariable("id") Long quizId) {
        quizService.delete(quizId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
