package com.backend.elearning.order.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.CourseAssignPromotion;
import com.backend.elearning.order.model.PromotionPostVM;
import com.backend.elearning.order.model.PromotionVM;
import com.backend.elearning.order.service.PromotionService;
import jakarta.validation.Valid;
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
public class PromotionController {

    private final PromotionService promotionService;

    public PromotionController(PromotionService promotionService) {
        this.promotionService = promotionService;
    }

    @PostMapping("/admin/promotions")
    public ResponseEntity<ApiResponse<PromotionVM>> create(@Valid @RequestBody PromotionPostVM promotionPostVM) {
        PromotionVM promotionVM = promotionService.create(promotionPostVM);
        return ResponseEntity.ok(ApiResponse.success(promotionVM));
    }

    @PutMapping("/admin/promotions/{promotionId}")
    public ResponseEntity<ApiResponse<PromotionVM>> update(
            @Valid @RequestBody PromotionPostVM promotionPostVM, @PathVariable("promotionId") Long promotionId) {
        PromotionVM promotionVM = promotionService.update(promotionPostVM, promotionId);
        return ResponseEntity.ok(ApiResponse.success(promotionVM));
    }

    @PostMapping("/admin/add/course/{courseId}/to/promotion/{promotionId}")
    public ResponseEntity<ApiResponse<Void>> addCourse(
            @PathVariable("courseId") Long courseId, @PathVariable("promotionId") Long promotionId) {
        promotionService.addCourseToPromotion(promotionId, courseId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @DeleteMapping("/admin/remove/course/{courseId}/from/promotion/{promotionId}")
    public ResponseEntity<ApiResponse<Void>> removeCourse(
            @PathVariable("courseId") Long courseId, @PathVariable("promotionId") Long promotionId) {

        promotionService.removeCourseFromPromotion(promotionId, courseId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @DeleteMapping("/admin/promotions/{promotionId}")
    public ResponseEntity<ApiResponse<Void>> remove(@PathVariable("promotionId") Long promotionId) {

        promotionService.deletePromotion(promotionId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @GetMapping("/admin/courses/promotions/{promotionId}")
    public ResponseEntity<ApiResponse<List<CourseAssignPromotion>>> getAssignableCourses(
            @PathVariable("promotionId") Long promotionId) {
        return ResponseEntity.ok(ApiResponse.success(promotionService.getAssignableCourses(promotionId)));
    }

    @GetMapping("/admin/promotions/paging")
    public ResponseEntity<ApiResponse<PageResponse<PromotionVM>>> getPageable(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER) int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    int pageSize) {
        PageResponse<PromotionVM> pageablePromotions = promotionService.getPageablePromotions(pageNum, pageSize);
        return ResponseEntity.ok(ApiResponse.success(pageablePromotions));
    }
}
