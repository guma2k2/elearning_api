package com.backend.elearning.media.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.media.model.VideoPostVM;
import com.backend.elearning.media.model.VideoUploadVM;
import com.backend.elearning.media.model.VideoVM;
import com.backend.elearning.media.service.VideoService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/videos")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class VideoController {

    VideoService videoService;

    @PostMapping
    public ResponseEntity<ApiResponse<VideoUploadVM>> createUpload(@Valid @RequestBody VideoPostVM request) {
        return ResponseEntity.ok(ApiResponse.success(videoService.createUpload(request)));
    }

    @PostMapping("/{id}/complete")
    public ResponseEntity<ApiResponse<VideoVM>> complete(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(ApiResponse.success(videoService.complete(id)));
    }
}
