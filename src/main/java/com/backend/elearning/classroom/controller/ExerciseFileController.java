package com.backend.elearning.classroom.controller;
import com.backend.elearning.classroom.model.ExerciseFilePostVM;
import com.backend.elearning.classroom.model.ExerciseFileVM;
import com.backend.elearning.classroom.service.ExerciseFileService;
import com.backend.elearning.common.response.ApiResponse;

import com.backend.elearning.classroom.model.ReferenceFileVM;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ExerciseFileController {

    private final ExerciseFileService exerciseFileService;

    public ExerciseFileController(ExerciseFileService exerciseFileService) {
        this.exerciseFileService = exerciseFileService;
    }

    @PostMapping("/exercise-files")
    public ResponseEntity<ApiResponse<ExerciseFileVM>> create (
            @RequestBody ExerciseFilePostVM exerciseFilePostVM
    ) {
        ExerciseFileVM exerciseFileVM = exerciseFileService.create(exerciseFilePostVM);
        return ResponseEntity.ok(ApiResponse.success(exerciseFileVM));
    }

    @PutMapping("/exercise-files/{id}")
    public ResponseEntity<ApiResponse<ExerciseFileVM>> update (
            @RequestBody ExerciseFilePostVM exerciseFilePostVM,
            @PathVariable("id") Long id
    ) {
        ExerciseFileVM exerciseFileVM = exerciseFileService.update(exerciseFilePostVM, id);
        return ResponseEntity.ok(ApiResponse.success(exerciseFileVM));
    }


    @DeleteMapping("/exercise-files/{id}")
    public ResponseEntity<ApiResponse<String>> delete (
            @PathVariable("id") Long id
    ) {
        exerciseFileService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("deleted"));
    }
}
