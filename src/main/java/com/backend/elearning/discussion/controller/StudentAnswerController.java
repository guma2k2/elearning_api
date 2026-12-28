package com.backend.elearning.discussion.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.AnswerPutVM;
import com.backend.elearning.discussion.model.StudentAnswerPostVM;
import com.backend.elearning.discussion.service.StudentAnswerService;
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
public class StudentAnswerController {

    private final StudentAnswerService studentAnswerService;

    public StudentAnswerController(StudentAnswerService studentAnswerService) {
        this.studentAnswerService = studentAnswerService;
    }

    @PostMapping("/student-answer")
    public ResponseEntity<ApiResponse<AnswerLecture>> create(
            @Valid @RequestBody StudentAnswerPostVM studentAnswerPostVM) {
        AnswerLecture studentAnswerVM = studentAnswerService.create(studentAnswerPostVM);
        return ResponseEntity.ok(ApiResponse.success(studentAnswerVM));
    }

    @PutMapping("/student-answer/{id}")
    public ResponseEntity<ApiResponse<AnswerLecture>> update(
            @Valid @RequestBody AnswerPutVM answerPutVM, @PathVariable("id") Long id) {
        AnswerLecture studentAnswerVM = studentAnswerService.update(answerPutVM, id);
        return ResponseEntity.ok(ApiResponse.success(studentAnswerVM));
    }

    @DeleteMapping("/student-answer/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("id") Long id) {
        studentAnswerService.delete(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
