package com.backend.elearning.course.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.CourseAssignPromotion;
import com.backend.elearning.course.model.CourseLearningVm;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.model.CoursePostVM;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.CourseStatusPostVM;
import com.backend.elearning.course.model.CourseVM;
import com.backend.elearning.course.service.CourseService;
import java.util.List;
import org.springframework.data.domain.Pageable;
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

    @GetMapping("/courses/spec")
    public ResponseEntity<ApiResponse<PageResponse<CourseVM>>> testSpecification(
            Pageable pageable,
            @RequestParam(value = "course", required = false) String[] course,
            @RequestParam(value = "category", required = false) String[] category) {

        PageResponse<CourseVM> pageableCourses =
                courseService.advanceSearchWithSpecifications(pageable, course, category);
        return ResponseEntity.ok(ApiResponse.success(pageableCourses));
    }

    @GetMapping("/admin/courses/paging")
    public ResponseEntity<ApiResponse<PageResponse<CourseVM>>> getPageableCourse(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER) int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE) int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) CourseStatus status) {

        PageResponse<CourseVM> pageableCourses = courseService.getPageableCourses(pageNum, pageSize, keyword, status);
        return ResponseEntity.ok(ApiResponse.success(pageableCourses));
    }

    @GetMapping("/courses/category/{categoryName}")
    public ResponseEntity<ApiResponse<List<CourseListGetVM>>> getPageableCourse(
            @PathVariable("categoryName") String categoryName,
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER) int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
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
                    int pageNum,
            @RequestParam(
                            value = "pageSize",
                            defaultValue = Constants.PageableConstant.DEFAULT_COURSE_PAGE_SIZE,
                            required = false)
                    int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "ratingStar", required = false) Float rating,
            @RequestParam(value = "level", required = false) List<String> level,
            @RequestParam(value = "free", required = false) List<Boolean> free,
            @RequestParam(value = "categoryName", required = false) String categoryName,
            @RequestParam(value = "topicId", required = false) Integer topicId) {
        PageResponse<CourseListGetVM> pageableCourses = courseService.getCoursesByMultiQuery(
                pageNum, pageSize, keyword, rating, level, free, categoryName, topicId);
        return ResponseEntity.ok(ApiResponse.success(pageableCourses));
    }

    @PostMapping("/admin/courses")
    public ResponseEntity<ApiResponse<CourseVM>> createCourse(@RequestBody CoursePostVM coursePostVM) {
        CourseVM courseVM = courseService.create(coursePostVM);
        return ResponseEntity.ok(ApiResponse.success(courseVM));
    }

    @PutMapping("/admin/courses/{id}/status")
    public ResponseEntity<ApiResponse<Void>> updateReview(
            @RequestBody CourseStatusPostVM courseStatusPostVM, @PathVariable("id") Long courseId) {
        courseService.updateStatusCourse(courseStatusPostVM, courseId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PutMapping("/admin/courses/{id}")
    public ResponseEntity<ApiResponse<CourseVM>> updateCourse(
            @RequestBody CoursePostVM coursePostVM, @PathVariable("id") Long courseId) {
        Long userId = 1L;
        CourseVM courseVM = courseService.update(coursePostVM, userId, courseId);
        return ResponseEntity.ok(ApiResponse.success(courseVM));
    }
    // this
    @GetMapping("/courses/{id}")
    public ResponseEntity<ApiResponse<CourseVM>> getCourseById(@PathVariable("id") Long courseId) {
        CourseVM courseVM = courseService.getCourseById(courseId);
        return ResponseEntity.ok(ApiResponse.success(courseVM));
    }

    @GetMapping("/courses/{slug}/learn")
    public ResponseEntity<ApiResponse<CourseLearningVm>> getCourseBySlug(@PathVariable("slug") String slug) {
        CourseLearningVm course = courseService.getCourseBySlug(slug);
        return ResponseEntity.ok(ApiResponse.success(course));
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
