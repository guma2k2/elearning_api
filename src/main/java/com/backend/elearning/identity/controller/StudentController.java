package com.backend.elearning.identity.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.EmailChangeConfirmVM;
import com.backend.elearning.identity.model.EmailChangeRequestVM;
import com.backend.elearning.identity.model.PasswordChangeVM;
import com.backend.elearning.identity.model.StudentListGetVM;
import com.backend.elearning.identity.model.StudentPutVM;
import com.backend.elearning.identity.model.UserVm;
import com.backend.elearning.identity.service.StudentAccountService;
import com.backend.elearning.identity.service.StudentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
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
public class StudentController {

    private final StudentService studentService;

    private final StudentAccountService studentAccountService;

    public StudentController(StudentService studentService, StudentAccountService studentAccountService) {
        this.studentService = studentService;
        this.studentAccountService = studentAccountService;
    }

    @GetMapping("/admin/students/paging")
    public ResponseEntity<ApiResponse<PageResponse<StudentListGetVM>>> getStudents(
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
        return ResponseEntity.ok(ApiResponse.success(studentService.getStudents(pageNum, pageSize, keyword)));
    }

    @PutMapping("/admin/students/{id}/status/{status}")
    public ResponseEntity<ApiResponse<Void>> updateReview(
            @PathVariable("status") boolean status, @PathVariable("id") Long studentId) {
        studentService.updateStatusStudent(status, studentId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PutMapping("/students/profile")
    public ResponseEntity<ApiResponse<UserVm>> updateProfile(@Valid @RequestBody StudentPutVM studentPutVM) {
        UserVm userVm = studentService.updateProfileStudent(studentPutVM);
        return ResponseEntity.ok(ApiResponse.success(userVm));
    }

    @PostMapping("/students/email/change-request")
    public ResponseEntity<ApiResponse<Void>> requestEmailChange(@Valid @RequestBody EmailChangeRequestVM request) {
        studentAccountService.requestEmailChange(request);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PutMapping("/students/email")
    public ResponseEntity<ApiResponse<AuthenticationVm>> confirmEmailChange(
            @Valid @RequestBody EmailChangeConfirmVM request, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                ApiResponse.success(studentAccountService.confirmEmailChange(request, ClientDevice.from(httpRequest))));
    }

    @PutMapping("/students/password")
    public ResponseEntity<ApiResponse<AuthenticationVm>> changePassword(
            @Valid @RequestBody PasswordChangeVM request, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                ApiResponse.success(studentAccountService.changePassword(request, ClientDevice.from(httpRequest))));
    }
}
