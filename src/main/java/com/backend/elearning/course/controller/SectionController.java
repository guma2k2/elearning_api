package com.backend.elearning.course.controller;
import com.backend.elearning.course.model.SectionPostVM;
import com.backend.elearning.course.model.SectionVM;
import com.backend.elearning.course.service.SectionService;
import com.backend.elearning.common.response.ApiResponse;

import com.backend.elearning.course.model.CourseVM;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class SectionController {

    private final SectionService sectionService;


    public SectionController(SectionService sectionService) {
        this.sectionService = sectionService;
    }

    @PostMapping("/admin/sections")
    public ResponseEntity<ApiResponse<SectionVM>> createCourse (
            @RequestBody SectionPostVM sectionPostVM
    ) {
        SectionVM sectionVM = sectionService.create(sectionPostVM);
        return ResponseEntity.ok(ApiResponse.success(sectionVM));
    }

    @GetMapping("/admin/sections/{id}")
    public ResponseEntity<ApiResponse<SectionVM>> getSectionById (
            @PathVariable("id") Long sectionId
    ) {
        SectionVM sectionVM = sectionService.getById(sectionId, null);
        return ResponseEntity.ok(ApiResponse.success(sectionVM));
    }

    @PutMapping("/admin/sections/{id}")
    public ResponseEntity<ApiResponse<SectionVM>> updateCourse (
            @RequestBody SectionPostVM sectionPostVM,
            @PathVariable("id") Long id
    ) {
        SectionVM sectionVM = sectionService.update(sectionPostVM, id);
        return ResponseEntity.ok(ApiResponse.success(sectionVM));
    }
    @DeleteMapping("/admin/sections/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteSectionById (
            @PathVariable("id") Long sectionId
    ) {
        sectionService.delete(sectionId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
