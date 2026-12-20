package com.backend.elearning.classroom.controller;
import com.backend.elearning.classroom.model.Classroom;
import com.backend.elearning.classroom.model.ClassroomGetVM;
import com.backend.elearning.classroom.model.ClassroomPostVM;
import com.backend.elearning.classroom.model.ClassroomVM;
import com.backend.elearning.classroom.service.ClassroomService;
import com.backend.elearning.common.response.ApiResponse;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.CourseVM;
import com.backend.elearning.common.constant.Constants;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ClassroomController {

    private final ClassroomService classroomService;

    public ClassroomController(ClassroomService classroomService) {
        this.classroomService = classroomService;
    }

    @PostMapping("/classrooms")
    public ResponseEntity<ApiResponse<ClassroomVM>> create (
            @RequestBody ClassroomPostVM classroomPostVM
    ) {
        ClassroomVM classroomVM = classroomService.create(classroomPostVM);
        return ResponseEntity.ok(ApiResponse.success(classroomVM));
    }

    @PutMapping("/classrooms/{classroomId}")
    public ResponseEntity<ApiResponse<ClassroomVM>> update (
            @RequestBody ClassroomPostVM classroomPostVM,
            @PathVariable("classroomId") Long classroomId
    ) {
        ClassroomVM classroomVM = classroomService.update(classroomPostVM, classroomId);
        return ResponseEntity.ok(ApiResponse.success(classroomVM));
    }

    @GetMapping("/classrooms/course/{courseId}")
    public ResponseEntity<ApiResponse<List<ClassroomVM>>> getByCourseId (
            @PathVariable("courseId") Long courseId
    ) {
        List<ClassroomVM> classroomVMS = classroomService.getByCourseId(courseId);
        return ResponseEntity.ok(ApiResponse.success(classroomVMS));
    }


    @GetMapping("/classrooms/{classroomId}")
    public ResponseEntity<ApiResponse<ClassroomGetVM>> getById (
            @PathVariable("classroomId") Long classroomId
    ) {
        ClassroomGetVM classroomGetVM = classroomService.getById(classroomId);
        return ResponseEntity.ok(ApiResponse.success(classroomGetVM));
    }
}
