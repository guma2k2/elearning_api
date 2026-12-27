package com.backend.elearning.notification.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.notification.model.NotificationSettings;
import com.backend.elearning.notification.service.NotificationSettingsService;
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
@RequestMapping("/api/v1/admin/settings/notifications")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NotificationSettingsController {

    NotificationSettingsService notificationSettingsService;

    @GetMapping
    public ResponseEntity<ApiResponse<NotificationSettings>> getSettings() {
        return ResponseEntity.ok(ApiResponse.success(notificationSettingsService.getSettings()));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<NotificationSettings>> changeSettings(
            @Valid @RequestBody NotificationSettings request) {
        return ResponseEntity.ok(ApiResponse.success(notificationSettingsService.changeSettings(request)));
    }
}
