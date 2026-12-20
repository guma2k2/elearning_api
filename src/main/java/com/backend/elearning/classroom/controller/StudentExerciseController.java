package com.backend.elearning.classroom.controller;
import com.backend.elearning.classroom.model.StudentExerciseGetVM;
import com.backend.elearning.classroom.model.StudentExercisePostVM;
import com.backend.elearning.classroom.model.StudentExerciseVM;
import com.backend.elearning.classroom.service.StudentExerciseService;
import com.backend.elearning.common.response.ApiResponse;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class StudentExerciseController {

    private final StudentExerciseService studentExerciseService;

    public StudentExerciseController(StudentExerciseService studentExerciseService) {
        this.studentExerciseService = studentExerciseService;
    }


    @PostMapping("/student-exercises")
    public ResponseEntity<ApiResponse<StudentExerciseVM>> create (
            @RequestBody StudentExercisePostVM studentExercisePostVM
    ) {
        StudentExerciseVM studentExerciseVM = studentExerciseService.create(studentExercisePostVM);
        return ResponseEntity.ok(ApiResponse.success(studentExerciseVM));
    }

    @PutMapping("/student-exercises/{id}")
    public ResponseEntity<ApiResponse<StudentExerciseVM>> update (
            @RequestBody StudentExercisePostVM studentExercisePostVM,
            @PathVariable("id") Long id
    ) {
        StudentExerciseVM studentExerciseVM = studentExerciseService.update(studentExercisePostVM, id);
        return ResponseEntity.ok(ApiResponse.success(studentExerciseVM));
    }

    @DeleteMapping("/student-exercises/{id}")
    public ResponseEntity<ApiResponse<String>> delete (
          @PathVariable("id")  Long id
    ) {
        studentExerciseService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("deleted "));
    }

    @GetMapping("/student-exercises/exercise/{exerciseId}")
    public ResponseEntity<ApiResponse<StudentExerciseVM>> getByExerciseAndStudent (
            @PathVariable("exerciseId")  Long exerciseId
    ) {
        StudentExerciseVM studentExerciseVM = studentExerciseService.getByExerciseId(exerciseId);
        if (studentExerciseVM == null) {
            return ResponseEntity.ok(ApiResponse.successWithNoContent());
        }
        return ResponseEntity.ok(ApiResponse.success(studentExerciseVM));
    }

    @GetMapping("/student-exercises/exercise/{exerciseId}/list")
    public ResponseEntity<ApiResponse<List<StudentExerciseGetVM>>> getByExrcise (
            @PathVariable("exerciseId")  Long exerciseId
    ) {
        List<StudentExerciseGetVM> studentExerciseVMS = studentExerciseService.getListByExerciseId(exerciseId);
        return ResponseEntity.ok(ApiResponse.success(studentExerciseVMS));
    }
}
