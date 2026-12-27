package com.backend.elearning.order.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.CourseAssignPromotion;
import com.backend.elearning.order.model.PromotionPostVM;
import com.backend.elearning.order.model.PromotionVM;
import java.util.List;

public interface PromotionService {

    PromotionVM create(PromotionPostVM promotionPostVM);

    PromotionVM update(PromotionPostVM promotionPostVM, Long id);

    void addCourseToPromotion(Long promotionId, Long courseId);

    void removeCourseFromPromotion(Long promotionId, Long courseId);

    void deletePromotion(Long promotionId);

    /** Returns the courses of this promotion, and those that can be added to it. */
    List<CourseAssignPromotion> getAssignableCourses(Long promotionId);

    PageResponse<PromotionVM> getPageablePromotions(int pageNum, int pageSize);
}
