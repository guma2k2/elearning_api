package com.backend.elearning.identity.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.MfaVerifyVM;
import com.backend.elearning.identity.model.TotpConfirmVM;
import com.backend.elearning.identity.model.TotpDisableVM;
import com.backend.elearning.identity.model.TotpSetupPostVM;
import com.backend.elearning.identity.model.TotpSetupVM;
import com.backend.elearning.identity.model.TotpStatusVM;
import com.backend.elearning.identity.service.MfaLoginService;
import com.backend.elearning.identity.service.MfaSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class MfaController {

    MfaLoginService mfaLoginService;
    MfaSettingsService mfaSettingsService;

    // Under /auth, because the caller is not logged in yet.
    @PostMapping("/auth/mfa/verify")
    @Operation(
            method = "POST",
            summary = "Finish the login of an account with MFA",
            description = "Send a request via this API with the challenge of the login and a code to get a token")
    public ResponseEntity<ApiResponse<AuthenticationVm>> verify(
            @Valid @RequestBody MfaVerifyVM request, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.success(mfaLoginService.verify(request, ClientDevice.from(httpRequest))));
    }

    @GetMapping("/mfa/totp")
    @Operation(
            method = "GET",
            summary = "Get the MFA status of the current account",
            description = "Send a request via this API to see whether MFA is on")
    public ResponseEntity<ApiResponse<TotpStatusVM>> getStatus() {
        return ResponseEntity.ok(ApiResponse.success(mfaSettingsService.getStatus()));
    }

    @PostMapping("/mfa/totp/setup")
    @Operation(
            method = "POST",
            summary = "Start the MFA setup of the current account",
            description =
                    "Send a request via this API with the current password to get a new secret for an authenticator app")
    public ResponseEntity<ApiResponse<TotpSetupVM>> startSetup(@Valid @RequestBody TotpSetupPostVM request) {
        return ResponseEntity.ok(ApiResponse.success(mfaSettingsService.startSetup(request)));
    }

    @PostMapping("/mfa/totp/confirm")
    @Operation(
            method = "POST",
            summary = "Turn MFA on",
            description = "Send a request via this API with a code of the new secret. It ends every other session")
    public ResponseEntity<ApiResponse<Void>> confirmSetup(@Valid @RequestBody TotpConfirmVM request) {
        mfaSettingsService.confirmSetup(request);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PostMapping("/mfa/totp/disable")
    @Operation(
            method = "POST",
            summary = "Turn MFA off",
            description = "Send a request via this API with the current password and a code")
    public ResponseEntity<ApiResponse<Void>> turnOff(@Valid @RequestBody TotpDisableVM request) {
        mfaSettingsService.turnOff(request);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @DeleteMapping("/admin/students/{id}/mfa")
    @Operation(
            method = "DELETE",
            summary = "Remove the MFA of a student",
            description =
                    "Send a request via this API with role ADMIN for a student who lost their phone. It ends their sessions")
    public ResponseEntity<ApiResponse<Void>> removeFromStudent(@PathVariable("id") Long id) {
        mfaSettingsService.removeFromOther(new AccountRef(AccountType.STUDENT, id));
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @DeleteMapping("/admin/users/{id}/mfa")
    @Operation(
            method = "DELETE",
            summary = "Remove the MFA of a staff user",
            description =
                    "Send a request via this API with role ADMIN for a staff user who lost their phone. It ends their sessions")
    public ResponseEntity<ApiResponse<Void>> removeFromStaff(@PathVariable("id") Long id) {
        mfaSettingsService.removeFromOther(new AccountRef(AccountType.STAFF, id));
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
