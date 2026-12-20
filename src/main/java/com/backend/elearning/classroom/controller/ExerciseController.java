package com.backend.elearning.classroom.controller;
import com.backend.elearning.classroom.model.ExerciseDetailVM;
import com.backend.elearning.classroom.model.ExercisePostVM;
import com.backend.elearning.classroom.model.ExerciseVM;
import com.backend.elearning.classroom.service.ExerciseService;
import com.backend.elearning.common.response.ApiResponse;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ExerciseController {

    private final ExerciseService exerciseService;

    public ExerciseController(ExerciseService exerciseService) {
        this.exerciseService = exerciseService;
    }

    @PostMapping("/exercises")
    public ResponseEntity<ApiResponse<ExerciseVM>> create (
            @RequestBody ExercisePostVM referencePostVM
    ) {
        ExerciseVM referenceVM = exerciseService.create(referencePostVM);
        return ResponseEntity.ok(ApiResponse.success(referenceVM));
    }

    @PutMapping("/exercises/{exerciseId}")
    public ResponseEntity<ApiResponse<ExerciseVM>> update (
            @RequestBody ExercisePostVM referencePostVM,
            @PathVariable("exerciseId") Long exerciseId
    ) {
        ExerciseVM referenceVM = exerciseService.update(referencePostVM, exerciseId);
        return ResponseEntity.ok(ApiResponse.success(referenceVM));
    }

    @GetMapping("/exercises/{exerciseId}")
    public ResponseEntity<ApiResponse<ExerciseDetailVM>> get (
            @PathVariable("exerciseId") Long exerciseId
    ) {
        ExerciseDetailVM response = exerciseService.getById(exerciseId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @DeleteMapping("/exercises/{exerciseId}")
    public ResponseEntity<ApiResponse<String>> delete (
          @PathVariable("exerciseId")  Long exerciseId
    ) {
        exerciseService.delete(exerciseId);
        return ResponseEntity.ok(ApiResponse.success("deleted "));
    }
}
