package com.backend.elearning.learning.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.learning.model.QuizAttemptPostVM;
import com.backend.elearning.learning.model.QuizAttemptVM;
import com.backend.elearning.learning.service.LearningQuizService;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/learning-quizzes")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LearningQuizController {
    LearningQuizService learningQuizService;

    @PostMapping("/{quizId}/attempts")
    public ResponseEntity<ApiResponse<QuizAttemptVM>> submit(
            @PathVariable("quizId") Long quizId, @Valid @RequestBody QuizAttemptPostVM request) {
        return ResponseEntity.ok(ApiResponse.success(learningQuizService.submit(quizId, request)));
    }
}
