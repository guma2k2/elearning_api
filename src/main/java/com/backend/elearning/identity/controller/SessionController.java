package com.backend.elearning.identity.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.identity.model.SessionVm;
import com.backend.elearning.identity.service.LoginSessionService;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sessions")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SessionController {

    LoginSessionService loginSessionService;

    @GetMapping
    @Operation(
            method = "GET",
            summary = "Get the logged-in devices of the current account",
            description = "Send a request via this API to get the active sessions, the last used first")
    public ResponseEntity<ApiResponse<List<SessionVm>>> getSessions() {
        return ResponseEntity.ok(ApiResponse.success(loginSessionService.getOwn()));
    }

    // A string, so an id in the wrong format gets the same error as an unknown one.
    @DeleteMapping("/{id}")
    @Operation(
            method = "DELETE",
            summary = "Log out one device",
            description = "Send a request via this API to end one session of the current account")
    public ResponseEntity<ApiResponse<Void>> endSession(@PathVariable("id") String id) {
        loginSessionService.endOwn(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @DeleteMapping
    @Operation(
            method = "DELETE",
            summary = "Log out all other devices",
            description = "Send a request via this API to end every session except the current one")
    public ResponseEntity<ApiResponse<Void>> endOtherSessions() {
        loginSessionService.endOthers();
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
