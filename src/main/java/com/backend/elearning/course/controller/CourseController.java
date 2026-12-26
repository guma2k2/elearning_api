package com.backend.elearning.course.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.CourseAssignPromotion;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.model.CoursePostVM;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.CourseStatusPostVM;
import com.backend.elearning.course.model.CourseVM;
import com.backend.elearning.course.model.ELevel;
import com.backend.elearning.course.model.StaffCourseVM;
import com.backend.elearning.course.service.CourseService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.ResponseEntity;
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
public class CourseController {

    private final CourseService courseService;

    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    @GetMapping("/admin/courses/paging")
    public ResponseEntity<ApiResponse<PageResponse<StaffCourseVM>>> getPageableCourse(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) CourseStatus status,
            @RequestParam(value = "editedSinceReview", defaultValue = "false") boolean editedSinceReview) {

        PageResponse<StaffCourseVM> pageableCourses =
                courseService.getPageableCourses(pageNum, pageSize, keyword, status, editedSinceReview);
        return ResponseEntity.ok(ApiResponse.success(pageableCourses));
    }

    @GetMapping("/courses/category/{categoryName}")
    public ResponseEntity<ApiResponse<List<CourseListGetVM>>> getPageableCourse(
            @PathVariable("categoryName") String categoryName,
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize) {
        List<CourseListGetVM> courseListGetVMS = courseService.getCoursesByCategory(categoryName, pageNum, pageSize);
        return ResponseEntity.ok(ApiResponse.success(courseListGetVMS));
    }

    @GetMapping("/courses/search")
    public ResponseEntity<ApiResponse<PageResponse<CourseListGetVM>>> getCoursesByMultiQueryWithPageable(
            @RequestParam(
                            value = "pageNum",
                            defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER,
                            required = false)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(
                            value = "pageSize",
                            defaultValue = Constants.PageableConstant.DEFAULT_COURSE_PAGE_SIZE,
                            required = false)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "ratingStar", required = false) Double rating,
            @RequestParam(value = "level", required = false) List<ELevel> level,
            @RequestParam(value = "free", required = false) List<Boolean> free,
            @RequestParam(value = "categoryName", required = false) String categoryName) {
        PageResponse<CourseListGetVM> pageableCourses =
                courseService.getCoursesByMultiQuery(pageNum, pageSize, keyword, rating, level, free, categoryName);
        return ResponseEntity.ok(ApiResponse.success(pageableCourses));
    }

    @PostMapping("/admin/courses")
    public ResponseEntity<ApiResponse<StaffCourseVM>> createCourse(@Valid @RequestBody CoursePostVM coursePostVM) {
        StaffCourseVM courseVM = courseService.create(coursePostVM);
        return ResponseEntity.ok(ApiResponse.success(courseVM));
    }

    @GetMapping("/admin/courses/{id}")
    public ResponseEntity<ApiResponse<StaffCourseVM>> getCourseForStaff(@PathVariable("id") Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(courseService.getCourseByIdForStaff(courseId)));
    }

    @PutMapping("/admin/courses/{id}/status")
    public ResponseEntity<ApiResponse<Void>> updateReview(
            @Valid @RequestBody CourseStatusPostVM courseStatusPostVM, @PathVariable("id") Long courseId) {
        courseService.updateStatusCourse(courseStatusPostVM, courseId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PostMapping("/admin/courses/{id}/submit")
    public ResponseEntity<ApiResponse<Void>> submit(@PathVariable("id") Long courseId) {
        courseService.submit(courseId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PostMapping("/admin/courses/{id}/unpublish")
    public ResponseEntity<ApiResponse<Void>> unpublish(@PathVariable("id") Long courseId) {
        courseService.unpublish(courseId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PutMapping("/admin/courses/{id}")
    public ResponseEntity<ApiResponse<StaffCourseVM>> updateCourse(
            @Valid @RequestBody CoursePostVM coursePostVM, @PathVariable("id") Long courseId) {
        StaffCourseVM courseVM = courseService.update(coursePostVM, courseId);
        return ResponseEntity.ok(ApiResponse.success(courseVM));
    }
    // this
    @GetMapping("/courses/{id}")
    public ResponseEntity<ApiResponse<CourseVM>> getCourseById(@PathVariable("id") Long courseId) {
        CourseVM courseVM = courseService.getCourseById(courseId);
        return ResponseEntity.ok(ApiResponse.success(courseVM));
    }

    @DeleteMapping("/admin/courses/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("id") Long id) {
        courseService.delete(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @GetMapping("/admin/courses/promotions/{promotionId}")
    public ResponseEntity<ApiResponse<List<CourseAssignPromotion>>> getByPromotionId(
            @PathVariable("promotionId") Long promotionId) {
        List<CourseAssignPromotion> courses = courseService.getByPromotionId(promotionId);
        return ResponseEntity.ok(ApiResponse.success(courses));
    }

    @GetMapping("/courses/suggestions")
    public ResponseEntity<ApiResponse<List<String>>> getSuggestions(@RequestParam("keyword") String keyword) {
        return ResponseEntity.ok(ApiResponse.success(courseService.getSuggestion(keyword)));
    }
}
