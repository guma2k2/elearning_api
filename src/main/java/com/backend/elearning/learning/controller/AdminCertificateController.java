package com.backend.elearning.learning.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.learning.model.CertificateRevokeVM;
import com.backend.elearning.learning.service.CertificateService;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/certificates")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AdminCertificateController {
    CertificateService certificateService;

    @PutMapping("/{code}/revoke")
    public ResponseEntity<ApiResponse<Void>> revoke(
            @PathVariable("code") String code, @Valid @RequestBody CertificateRevokeVM request) {
        certificateService.revoke(code, request.reason());
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
