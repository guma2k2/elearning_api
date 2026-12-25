package com.backend.elearning.learning.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.course.model.CourseLearningVm;
import com.backend.elearning.learning.model.LearningCourseVM;
import com.backend.elearning.learning.service.LearningCourseService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class LearningCourseController {
    private final LearningCourseService learningCourseService;

    public LearningCourseController(LearningCourseService learningCourseService) {
        this.learningCourseService = learningCourseService;
    }

    @GetMapping("/courses/{slug}/learn")
    public ResponseEntity<ApiResponse<CourseLearningVm>> getCourseForLearning(@PathVariable("slug") String slug) {
        return ResponseEntity.ok(ApiResponse.success(learningCourseService.getCourseForLearning(slug)));
    }

    @GetMapping("/learning-course/student")
    public ResponseEntity<ApiResponse<List<LearningCourseVM>>> getLearningCoursesByStudent() {
        List<LearningCourseVM> learningCoursesByStudent = learningCourseService.getByStudent();
        return ResponseEntity.ok(ApiResponse.success(learningCoursesByStudent));
    }

    @PostMapping("/learning-course")
    public ResponseEntity<ApiResponse<Void>> createCourse(@RequestParam("courseId") Long courseId) {
        learningCourseService.createLearningCourseForStudent(courseId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
