package com.backend.elearning.identity.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.identity.service.LoginLockService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LoginLockController {

    LoginLockService loginLockService;

    @DeleteMapping("/students/{id}/login-lock")
    @Operation(
            method = "DELETE",
            summary = "Unlock the login of a student",
            description = "Send a request via this API with role ADMIN. It also succeeds when the login is not locked")
    public ResponseEntity<ApiResponse<Void>> unlockStudent(@PathVariable("id") Long id) {
        loginLockService.unlock(new AccountRef(AccountType.STUDENT, id));
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @DeleteMapping("/users/{id}/login-lock")
    @Operation(
            method = "DELETE",
            summary = "Unlock the login of a staff user",
            description = "Send a request via this API with role ADMIN. It also succeeds when the login is not locked")
    public ResponseEntity<ApiResponse<Void>> unlockStaff(@PathVariable("id") Long id) {
        loginLockService.unlock(new AccountRef(AccountType.STAFF, id));
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
