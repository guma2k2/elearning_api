package com.backend.elearning.discussion.controller;
import com.backend.elearning.discussion.model.StudentAnswerPostVM;
import com.backend.elearning.discussion.service.StudentAnswerService;
import com.backend.elearning.common.response.ApiResponse;

import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.QuestionLecturePostVM;
import com.backend.elearning.discussion.model.QuestionLectureVM;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class StudentAnswerController {

    private final StudentAnswerService studentAnswerService;

    public StudentAnswerController(StudentAnswerService studentAnswerService) {
        this.studentAnswerService = studentAnswerService;
    }


    @PostMapping("/student-answer")
    public ResponseEntity<ApiResponse<AnswerLecture>> create (
            @RequestBody StudentAnswerPostVM studentAnswerPostVM
    ) {
        AnswerLecture studentAnswerVM = studentAnswerService.create(studentAnswerPostVM);
        return ResponseEntity.ok(ApiResponse.success(studentAnswerVM));
    }

    @PutMapping("/student-answer/{id}")
    public ResponseEntity<ApiResponse<AnswerLecture>> update (
            @RequestBody StudentAnswerPostVM studentAnswerPostVM,
            @PathVariable("id") Long id
    ) {
        AnswerLecture studentAnswerVM = studentAnswerService.update(studentAnswerPostVM, id);
        return ResponseEntity.ok(ApiResponse.success(studentAnswerVM));
    }

    @DeleteMapping("/student-answer/{id}")
    public ResponseEntity<ApiResponse<Void>> delete (
            @PathVariable("id") Long id
    ) {
        studentAnswerService.delete(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
