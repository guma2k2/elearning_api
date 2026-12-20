package com.backend.elearning.classroom.controller;
import com.backend.elearning.classroom.model.ReferencePostVM;
import com.backend.elearning.classroom.model.ReferenceVM;
import com.backend.elearning.classroom.service.ReferenceService;
import com.backend.elearning.common.response.ApiResponse;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReferenceController {

    private final ReferenceService referenceService;

    public ReferenceController(ReferenceService referenceService) {
        this.referenceService = referenceService;
    }

    @PostMapping("/references")
    public ResponseEntity<ApiResponse<ReferenceVM>> create (
            @RequestBody ReferencePostVM referencePostVM
    ) {
        ReferenceVM referenceVM = referenceService.create(referencePostVM);
        return ResponseEntity.ok(ApiResponse.success(referenceVM));
    }

    @PutMapping("/references/{referenceId}")
    public ResponseEntity<ApiResponse<ReferenceVM>> update (
            @RequestBody ReferencePostVM referencePostVM,
            Long referenceId
    ) {
        ReferenceVM referenceVM = referenceService.update(referencePostVM, referenceId);
        return ResponseEntity.ok(ApiResponse.success(referenceVM));
    }

    @DeleteMapping("/references/{referenceId}")
    public ResponseEntity<ApiResponse<String>> delete (
          @PathVariable("referenceId")  Long referenceId
    ) {
        referenceService.delete(referenceId);
        return ResponseEntity.ok(ApiResponse.success("deleted "));
    }
}
