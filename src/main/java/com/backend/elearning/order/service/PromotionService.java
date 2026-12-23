package com.backend.elearning.order.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.PromotionPostVM;
import com.backend.elearning.order.model.PromotionVM;

public interface PromotionService {

    PromotionVM create(PromotionPostVM promotionPostVM);

    PromotionVM update(PromotionPostVM promotionPostVM, Long id);

    void addCourseToPromotion(Long promotionId, Long courseId);

    void removeCourseFromPromotion(Long promotionId, Long courseId);

    void deletePromotion(Long promotionId);

    PageResponse<PromotionVM> getPageablePromotions(int pageNum, int pageSize);
}
