package com.backend.elearning.composition.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.identity.model.UserGetDetailVm;
import com.backend.elearning.identity.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class UserProfileCompositionController {

    private final UserService userService;
    private final CourseService courseService;

    @GetMapping("/users/{id}")
    @Operation(
            method = "GET",
            summary = "Get information of user by id",
            description = "Send a request via API to get information of user")
    public ResponseEntity<ApiResponse<UserGetDetailVm>> getUserProfile(@PathVariable("id") Long id) {
        UserGetDetailVm userProfile = userService.getUserProfile(id);
        List<CourseListGetVM> courseListGetVMS = courseService.getByUserId(id);
        userProfile.setCourses(courseListGetVMS);
        return ResponseEntity.ok(ApiResponse.success(userProfile));
    }
}
