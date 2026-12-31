package com.backend.elearning.media.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.media.model.MediaStorageSettings;
import com.backend.elearning.media.model.MediaStorageVM;
import com.backend.elearning.media.service.MediaStorageService;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/settings/media-storage")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class MediaStorageSettingsController {

    MediaStorageService mediaStorageService;

    @GetMapping
    public ResponseEntity<ApiResponse<MediaStorageVM>> getStorage() {
        return ResponseEntity.ok(ApiResponse.success(mediaStorageService.getStorage()));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<MediaStorageVM>> changeSettings(
            @Valid @RequestBody MediaStorageSettings request) {
        return ResponseEntity.ok(ApiResponse.success(mediaStorageService.changeSettings(request)));
    }
}
