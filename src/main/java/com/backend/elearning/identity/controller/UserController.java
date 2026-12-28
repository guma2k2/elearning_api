package com.backend.elearning.identity.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.identity.model.PasswordChangeVM;
import com.backend.elearning.identity.model.StaffEmailChangeVM;
import com.backend.elearning.identity.model.StaffUserVM;
import com.backend.elearning.identity.model.UserListGetVM;
import com.backend.elearning.identity.model.UserPostVm;
import com.backend.elearning.identity.model.UserPutVm;
import com.backend.elearning.identity.model.UserVm;
import com.backend.elearning.identity.service.StaffAccountService;
import com.backend.elearning.identity.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Validated
public class UserController {

    private final UserService userService;
    private final StaffAccountService staffAccountService;

    public UserController(UserService userService, StaffAccountService staffAccountService) {
        this.userService = userService;
        this.staffAccountService = staffAccountService;
    }

    @GetMapping("/admin/users/{id}")
    @Operation(
            method = "GET",
            summary = "Get information of user by id",
            description = "Send a request via API with role ADMIN to get information of user")
    public ResponseEntity<ApiResponse<StaffUserVM>> getUser(@PathVariable("id") Long id) {
        return ResponseEntity.ok(ApiResponse.success(userService.getUser(id)));
    }

    @GetMapping("/admin/users/paging")
    @Operation(
            method = "GET",
            summary = "Get list information of user by pageNum, pageSize, keyword",
            description = "Send a request via API to get information of user")
    public ResponseEntity<ApiResponse<PageResponse<UserListGetVM>>> getUser(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return ResponseEntity.ok(ApiResponse.success(userService.getUsers(pageNum, pageSize, keyword)));
    }

    @PostMapping("/admin/users")
    @Operation(
            method = "POST",
            summary = "Save information of user",
            description = "Send a request via API to save user")
    public ResponseEntity<ApiResponse<UserVm>> create(@Valid @RequestBody UserPostVm userPostVm) {
        UserVm savedUser = userService.create(userPostVm);
        return ResponseEntity.ok(ApiResponse.success(savedUser));
    }

    @PutMapping("/admin/users/{id}")
    @Operation(
            method = "PUT",
            summary = "Update information of user by id",
            description = "Send a request via API to update user")
    public ResponseEntity<ApiResponse<UserVm>> update(
            @Valid @RequestBody UserPutVm userPostVm, @PathVariable("id") Long id) {
        UserVm userVm = staffAccountService.update(userPostVm, id);
        return ResponseEntity.ok(ApiResponse.success(userVm));
    }

    @PutMapping("/admin/users/password")
    @Operation(
            method = "PUT",
            summary = "Change the password of the logged-in staff user",
            description = "Send a request via API with the current password to change your own password")
    public ResponseEntity<ApiResponse<Void>> changePassword(@Valid @RequestBody PasswordChangeVM request) {
        staffAccountService.changePassword(request);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PutMapping("/admin/users/email")
    @Operation(
            method = "PUT",
            summary = "Change the email of the logged-in staff user",
            description = "Send a request via API with the current password to change your own email")
    public ResponseEntity<ApiResponse<Void>> changeEmail(@Valid @RequestBody StaffEmailChangeVM request) {
        staffAccountService.changeEmail(request);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @DeleteMapping("/admin/users/{id}")
    @Operation(
            method = "DELETE",
            summary = "Delete information of user by id",
            description = "Send a request via API by ROLE ADMIN to delete user")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("id") Long id) {
        userService.delete(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PutMapping("/admin/users/{id}/status/{status}")
    @Operation(
            method = "PUT",
            summary = "Update status of user by id",
            description = "Send a request via API to update status of user")
    public ResponseEntity<ApiResponse<Void>> updateReview(
            @PathVariable("status") boolean status, @PathVariable("id") Long userId) {
        userService.updateStatus(status, userId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
