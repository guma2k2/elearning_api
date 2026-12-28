package com.backend.elearning.course.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.course.model.LecturePostVM;
import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.media.model.VideoLinkVM;
import jakarta.validation.Valid;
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
public class LectureController {
    private final LectureService lectureService;

    public LectureController(LectureService lectureService) {
        this.lectureService = lectureService;
    }

    @PostMapping("/admin/lectures")
    public ResponseEntity<ApiResponse<LectureVm>> createCourse(@Valid @RequestBody LecturePostVM lecturePostVM) {
        LectureVm lectureVm = lectureService.create(lecturePostVM);
        return ResponseEntity.ok(ApiResponse.success(lectureVm));
    }

    @PutMapping("/admin/lectures/{id}")
    public ResponseEntity<ApiResponse<LectureVm>> update(
            @Valid @RequestBody LecturePostVM lecturePutVM, @PathVariable("id") Long lectureId) {
        LectureVm lectureVm = lectureService.update(lecturePutVM, lectureId);
        return ResponseEntity.ok(ApiResponse.success(lectureVm));
    }

    @GetMapping("/lectures/{id}/video")
    public ResponseEntity<ApiResponse<VideoLinkVM>> createWatchLink(@PathVariable("id") Long lectureId) {
        return ResponseEntity.ok(ApiResponse.success(lectureService.createWatchLink(lectureId)));
    }

    @DeleteMapping("/admin/lectures/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteLectureById(@PathVariable("id") Long lectureId) {
        lectureService.delete(lectureId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
