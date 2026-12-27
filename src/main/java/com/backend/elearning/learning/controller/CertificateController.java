package com.backend.elearning.learning.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.learning.model.CertificatePostVM;
import com.backend.elearning.learning.model.CertificateVM;
import com.backend.elearning.learning.service.CertificateService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/certificates")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CertificateController {
    CertificateService certificateService;

    @PostMapping
    public ResponseEntity<ApiResponse<CertificateVM>> issue(@Valid @RequestBody CertificatePostVM request) {
        return ResponseEntity.ok(ApiResponse.success(certificateService.issue(request.courseId())));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<CertificateVM>>> getOwn() {
        return ResponseEntity.ok(ApiResponse.success(certificateService.getOwn()));
    }

    /** Public, so that anyone with the code can verify the certificate. */
    @GetMapping("/{code}")
    public ResponseEntity<ApiResponse<CertificateVM>> verify(@PathVariable("code") String code) {
        return ResponseEntity.ok(ApiResponse.success(certificateService.verify(code)));
    }
}
