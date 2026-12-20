package com.backend.elearning.classroom.controller;
import com.backend.elearning.classroom.model.MeetingPostVM;
import com.backend.elearning.classroom.model.MeetingVM;
import com.backend.elearning.classroom.service.MeetingService;
import com.backend.elearning.common.response.ApiResponse;


import com.backend.elearning.classroom.model.ClassroomPostVM;
import com.backend.elearning.classroom.model.ClassroomVM;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class MeetingController {
    private final MeetingService meetingService;

    public MeetingController(MeetingService meetingService) {
        this.meetingService = meetingService;
    }


    @PostMapping("/meetings")
    public ResponseEntity<ApiResponse<MeetingVM>> create (
            @RequestBody MeetingPostVM meetingPostVM
    ) {
        MeetingVM meetingVM = meetingService.create(meetingPostVM);
        return ResponseEntity.ok(ApiResponse.success(meetingVM));
    }

    @PutMapping("/meetings/{meetingId}")
    public ResponseEntity<ApiResponse<MeetingVM>> update (
            @RequestBody MeetingPostVM meetingPostVM,
            @PathVariable("meetingId") Long meetingId
    ) {
        MeetingVM meetingVM = meetingService.update(meetingPostVM, meetingId);
        return ResponseEntity.ok(ApiResponse.success(meetingVM));
    }

    @DeleteMapping("/meetings/{meetingId}")
    public ResponseEntity<ApiResponse<String>> delete (
            @PathVariable("meetingId") Long meetingId
    ) {
        meetingService.delete( meetingId);
        return ResponseEntity.ok(ApiResponse.success("deleted"));
    }
}
