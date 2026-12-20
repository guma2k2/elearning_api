package com.backend.elearning.course.controller;
import com.backend.elearning.course.model.QuizPostVM;
import com.backend.elearning.course.model.QuizVM;
import com.backend.elearning.course.service.QuizService;
import com.backend.elearning.common.response.ApiResponse;

import com.backend.elearning.course.model.CourseVM;
import com.backend.elearning.course.model.LecturePostVM;
import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.course.model.SectionVM;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class QuizController {
    private final QuizService quizService;

    public QuizController(QuizService quizService) {
        this.quizService = quizService;
    }

    @PostMapping("/admin/quizzes")
    public ResponseEntity<ApiResponse<QuizVM>> createCourse (
            @RequestBody QuizPostVM quizPostVM
    ) {
        QuizVM quizVM = quizService.create(quizPostVM);
        return ResponseEntity.ok(ApiResponse.success(quizVM));
    }
    @PutMapping("/admin/quizzes/{id}")
    public ResponseEntity<ApiResponse<QuizVM>> update (
            @RequestBody QuizPostVM quizPostVM,
            @PathVariable("id") Long quizId
    ) {
        QuizVM quizVM = quizService.update(quizPostVM, quizId);
        return ResponseEntity.ok(ApiResponse.success(quizVM));
    }

    @DeleteMapping("/admin/quizzes/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteQuizById (
            @PathVariable("id") Long quizId
    ) {
        quizService.delete(quizId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}

