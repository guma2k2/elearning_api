package com.backend.elearning.learning.controller;
import com.backend.elearning.learning.model.LearningCourseVM;
import com.backend.elearning.learning.service.LearningCourseService;
import com.backend.elearning.common.response.ApiResponse;

import com.backend.elearning.course.model.LectureVm;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class LearningCourseController {
    private final LearningCourseService learningCourseService;


    public LearningCourseController(LearningCourseService learningCourseService) {
        this.learningCourseService = learningCourseService;
    }

    @GetMapping("/learning-course/student")
    public ResponseEntity<ApiResponse<List<LearningCourseVM>>> getLearningCoursesByStudent() {
        List<LearningCourseVM> learningCoursesByStudent = learningCourseService.getByStudent();
        return ResponseEntity.ok(ApiResponse.success(learningCoursesByStudent));
    }


    @PostMapping("/learning-course")
    public ResponseEntity<ApiResponse<Void>> createCourse (
            @RequestParam("courseId") Long courseId
    ) {
        learningCourseService.createLearningCourseForStudent(courseId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

}
