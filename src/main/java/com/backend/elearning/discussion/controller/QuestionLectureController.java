package com.backend.elearning.discussion.controller;
import com.backend.elearning.discussion.model.QuestionLectureGetVM;
import com.backend.elearning.discussion.model.QuestionLecturePostVM;
import com.backend.elearning.discussion.model.QuestionLectureVM;
import com.backend.elearning.discussion.service.QuestionLectureService;
import com.backend.elearning.common.response.ApiResponse;

import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.learning.model.NotePostVM;
import com.backend.elearning.learning.model.NoteVM;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class QuestionLectureController {

    private final QuestionLectureService questionLectureService;


    public QuestionLectureController(QuestionLectureService questionLectureService) {
        this.questionLectureService = questionLectureService;
    }
    @PostMapping("/question-lecture")
    public ResponseEntity<ApiResponse<QuestionLectureVM>> create (
            @RequestBody QuestionLecturePostVM questionLecturePostVM
    ) {
        QuestionLectureVM questionLectureVM = questionLectureService.create(questionLecturePostVM);
        return ResponseEntity.ok(ApiResponse.success(questionLectureVM));
    }

    @PutMapping("/question-lecture/{id}")
    public ResponseEntity<ApiResponse<QuestionLectureVM>> update (
            @RequestBody QuestionLecturePostVM questionLecturePostVM,
            @PathVariable("id") Long id
    ) {
        QuestionLectureVM questionLectureVM = questionLectureService.update(questionLecturePostVM, id);
        return ResponseEntity.ok(ApiResponse.success(questionLectureVM));
    }

    @DeleteMapping("/question-lecture/{id}")
    public ResponseEntity<ApiResponse<Void>> delete (
            @PathVariable("id") Long id
    ) {
        questionLectureService.delete(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @GetMapping("/question-lecture/lectures/{lectureId}")
    public ResponseEntity<ApiResponse<List<QuestionLectureGetVM>>> getByLectureId (
            @PathVariable("lectureId") Long lectureId
    ) {
        List<QuestionLectureGetVM> response = questionLectureService.getByLectureId(lectureId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/question-lecture/course/{courseId}")
    public ResponseEntity<ApiResponse<List<QuestionLectureGetVM>>> getByCourseId (
            @PathVariable("courseId") Long courseId
    ) {
        List<QuestionLectureGetVM> response = questionLectureService.getByCourse(courseId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/question-lecture/section/{sectionId}")
    public ResponseEntity<ApiResponse<List<QuestionLectureGetVM>>> getBySection (
            @PathVariable("sectionId") Long sectionId
    ) {
        List<QuestionLectureGetVM> response = questionLectureService.getBySection(sectionId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

}
