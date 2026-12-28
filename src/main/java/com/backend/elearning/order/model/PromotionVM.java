package com.backend.elearning.order.model;

import java.time.Instant;

public record PromotionVM(Long id, String name, int discountPercent, Instant startTime, Instant endTime) {

    public static PromotionVM fromModel(Promotion promotion) {
        return new PromotionVM(
                promotion.getId(),
                promotion.getName(),
                promotion.getDiscountPercent(),
                promotion.getStartTime(),
                promotion.getEndTime());
    }
}
