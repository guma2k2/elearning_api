package com.backend.elearning.order.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.order.model.RevenueShare;
import com.backend.elearning.order.service.RevenueShareService;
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
@RequestMapping("/api/v1/admin/settings/revenue-share")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RevenueShareController {

    RevenueShareService revenueShareService;

    @GetMapping
    public ResponseEntity<ApiResponse<RevenueShare>> getShare() {
        return ResponseEntity.ok(ApiResponse.success(revenueShareService.getShare()));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<RevenueShare>> changeShare(@Valid @RequestBody RevenueShare request) {
        return ResponseEntity.ok(ApiResponse.success(revenueShareService.changeShare(request)));
    }
}
