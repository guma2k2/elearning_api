package com.backend.elearning.classroom.controller;
import com.backend.elearning.classroom.model.ReferenceFilePostVM;
import com.backend.elearning.classroom.model.ReferenceFileVM;
import com.backend.elearning.classroom.service.ReferenceFileService;
import com.backend.elearning.common.response.ApiResponse;

import com.backend.elearning.classroom.model.MeetingPostVM;
import com.backend.elearning.classroom.model.MeetingVM;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReferenceFileController {

    private final ReferenceFileService referenceFileService;

    public ReferenceFileController(ReferenceFileService referenceFileService) {
        this.referenceFileService = referenceFileService;
    }

    @PostMapping("/referencefiles")
    public ResponseEntity<ApiResponse<ReferenceFileVM>> create (
            @RequestBody ReferenceFilePostVM referenceFilePostVM
    ) {
        ReferenceFileVM referenceFileVM = referenceFileService.create(referenceFilePostVM);
        return ResponseEntity.ok(ApiResponse.success(referenceFileVM));
    }


    @DeleteMapping("/referencefiles/{id}")
    public ResponseEntity<ApiResponse<String>> delete (
            @PathVariable("id") Long referenceFileId
    ) {
        referenceFileService.delete(referenceFileId);
        return ResponseEntity.ok(ApiResponse.success("deleted"));
    }
}
