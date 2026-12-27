package com.backend.elearning.learning.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.learning.model.NotePostVM;
import com.backend.elearning.learning.model.NoteVM;
import com.backend.elearning.learning.service.NoteService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class NoteController {

    private final NoteService noteService;

    public NoteController(NoteService noteService) {
        this.noteService = noteService;
    }

    @GetMapping("/notes/section/{sectionId}")
    public ResponseEntity<ApiResponse<List<NoteVM>>> getBySection(@PathVariable("sectionId") Long sectionId) {
        List<NoteVM> noteVMS = noteService.getBySectionStudent(sectionId);
        return ResponseEntity.ok(ApiResponse.success(noteVMS));
    }

    @GetMapping("/notes/course/{courseId}")
    public ResponseEntity<ApiResponse<List<NoteVM>>> getByCourse(@PathVariable("courseId") Long courseId) {
        List<NoteVM> noteVMS = noteService.getAllByCourse(courseId);
        return ResponseEntity.ok(ApiResponse.success(noteVMS));
    }

    @PostMapping("/notes")
    public ResponseEntity<ApiResponse<NoteVM>> createNote(@Valid @RequestBody NotePostVM notePostVM) {
        NoteVM noteVM = noteService.create(notePostVM);
        return ResponseEntity.ok(ApiResponse.success(noteVM));
    }

    @PutMapping("/notes")
    public ResponseEntity<ApiResponse<NoteVM>> update(@Valid @RequestBody NotePostVM notePostVM) {
        NoteVM noteVM = noteService.update(notePostVM);
        return ResponseEntity.ok(ApiResponse.success(noteVM));
    }

    @DeleteMapping("/notes/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("id") Long noteId) {
        noteService.delete(noteId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
