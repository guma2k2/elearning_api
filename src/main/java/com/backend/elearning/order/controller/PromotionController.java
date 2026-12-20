package com.backend.elearning.order.controller;
import com.backend.elearning.order.model.Promotion;
import com.backend.elearning.order.model.PromotionPostVM;
import com.backend.elearning.order.model.PromotionVM;
import com.backend.elearning.order.service.PromotionService;
import com.backend.elearning.common.response.ApiResponse;


import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.CouponPostVM;
import com.backend.elearning.order.model.CouponVM;
import com.backend.elearning.course.model.CourseVM;
import com.backend.elearning.common.constant.Constants;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class PromotionController {

    private final PromotionService promotionService;


    public PromotionController(PromotionService promotionService) {
        this.promotionService = promotionService;
    }


    @PostMapping("/admin/promotions")
    public ResponseEntity<ApiResponse<PromotionVM>> create (
            @RequestBody PromotionPostVM promotionPostVM
    ) {
        PromotionVM promotionVM = promotionService.create(promotionPostVM);
        return ResponseEntity.ok(ApiResponse.success(promotionVM));
    }


    @PutMapping("/admin/promotions/{promotionId}")
    public ResponseEntity<ApiResponse<PromotionVM>> update (
            @RequestBody PromotionPostVM promotionPostVM,
            @PathVariable("promotionId") Long promotionId
    ) {
        PromotionVM promotionVM = promotionService.update(promotionPostVM, promotionId);
        return ResponseEntity.ok(ApiResponse.success(promotionVM));
    }


    @PostMapping("/admin/add/course/{courseId}/to/promotion/{promotionId}")
    public ResponseEntity<ApiResponse<Void>> addCourse(@PathVariable("courseId") Long courseId,
                                          @PathVariable("promotionId") Long promotionId) {
        promotionService.addCourseToPromotion(promotionId, courseId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }


    @DeleteMapping("/admin/remove/course/{courseId}/from/promotion/{promotionId}")
    public ResponseEntity<ApiResponse<Void>> removeCourse(@PathVariable("courseId") Long courseId,
                                          @PathVariable("promotionId") Long promotionId) {

        promotionService.removeCourseFromPromotion(promotionId, courseId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());

    }

    @DeleteMapping("/admin/promotions/{promotionId}")
    public ResponseEntity<ApiResponse<Void>> remove(
            @PathVariable("courseId") Long promotionId) {

        promotionService.deletePromotion(promotionId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());

    }

    @GetMapping("/admin/promotions/paging")
    public ResponseEntity<ApiResponse<PageResponse<PromotionVM>>> getPageable (
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER) int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE) int pageSize
    ) {
        PageResponse<PromotionVM> pageablePromotions = promotionService.getPageablePromotions(pageNum, pageSize);
        return ResponseEntity.ok(ApiResponse.success(pageablePromotions));
    }
}
