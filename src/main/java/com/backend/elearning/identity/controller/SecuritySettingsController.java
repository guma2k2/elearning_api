package com.backend.elearning.identity.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.identity.model.AccountLockout;
import com.backend.elearning.identity.model.PasswordPolicy;
import com.backend.elearning.identity.model.PasswordRequirements;
import com.backend.elearning.identity.service.PasswordPolicyService;
import com.backend.elearning.identity.service.SecuritySettingsService;
import io.swagger.v3.oas.annotations.Operation;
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
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SecuritySettingsController {

    SecuritySettingsService securitySettingsService;
    PasswordPolicyService passwordPolicyService;

    // Under /auth, because people who register or forgot their password are not logged in.
    @GetMapping("/auth/password-policy")
    @Operation(
            method = "GET",
            summary = "Get the requirements for new passwords",
            description = "Send a request via this API to show the requirements that apply right now")
    public ResponseEntity<ApiResponse<PasswordRequirements>> getPasswordRequirements() {
        return ResponseEntity.ok(ApiResponse.success(passwordPolicyService.getRequirements()));
    }

    @GetMapping("/admin/settings/password-policy")
    @Operation(
            method = "GET",
            summary = "Get the password policy",
            description = "Send a request via this API with role ADMIN to get the saved requirements for new passwords")
    public ResponseEntity<ApiResponse<PasswordPolicy>> getPasswordPolicy() {
        return ResponseEntity.ok(ApiResponse.success(securitySettingsService.getPasswordPolicy()));
    }

    @PutMapping("/admin/settings/password-policy")
    @Operation(
            method = "PUT",
            summary = "Change the password policy",
            description =
                    "Send a request via this API with role ADMIN and every field. Existing passwords keep working")
    public ResponseEntity<ApiResponse<PasswordPolicy>> changePasswordPolicy(
            @Valid @RequestBody PasswordPolicy request) {
        return ResponseEntity.ok(ApiResponse.success(securitySettingsService.changePasswordPolicy(request)));
    }

    @GetMapping("/admin/settings/account-lockout")
    @Operation(
            method = "GET",
            summary = "Get the lockout settings",
            description = "Send a request via this API with role ADMIN to see when failed logins lock an email")
    public ResponseEntity<ApiResponse<AccountLockout>> getAccountLockout() {
        return ResponseEntity.ok(ApiResponse.success(securitySettingsService.getAccountLockout()));
    }

    @PutMapping("/admin/settings/account-lockout")
    @Operation(
            method = "PUT",
            summary = "Change the lockout settings",
            description = "Send a request via this API with role ADMIN and every field. Existing locks keep their end")
    public ResponseEntity<ApiResponse<AccountLockout>> changeAccountLockout(
            @Valid @RequestBody AccountLockout request) {
        return ResponseEntity.ok(ApiResponse.success(securitySettingsService.changeAccountLockout(request)));
    }
}
