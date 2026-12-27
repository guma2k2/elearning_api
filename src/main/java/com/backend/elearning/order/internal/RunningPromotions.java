package com.backend.elearning.order.internal;

import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.course.service.CoursePromotions;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RunningPromotions implements CoursePromotions {

    PromotionRepository promotionRepository;
    VietnamClock clock;

    @Override
    public Map<Long, Integer> findRunningDiscounts(Collection<Long> courseIds) {
        return promotionRepository.findDiscounts(courseIds, clock.now()).stream()
                .collect(Collectors.toMap(CourseDiscount::courseId, CourseDiscount::percent));
    }
}
