package com.backend.elearning.order.internal;

import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.order.model.InstructorEarning;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.order.model.RevenueShare;
import com.backend.elearning.order.service.RevenueShareService;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

/** Records what instructors earn from an order. The caller must have locked the student, so it happens only once. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EarningRecorder {

    InstructorEarningRepository earningRepository;
    RevenueShareService revenueShareService;
    VietnamClock clock;

    public void record(List<OrderDetail> soldDetails) {
        RevenueShare share = revenueShareService.getShare();
        // Not the time of the payment, so a finished month gets no new earnings.
        LocalDateTime now = clock.now();
        List<InstructorEarning> earnings = soldDetails.stream()
                // The money of a course that an admin owns belongs to the platform.
                .filter(detail -> detail.getCourse().getUser().getRole() == ERole.ROLE_INSTRUCTOR)
                .map(detail -> InstructorEarning.builder()
                        .instructor(detail.getCourse().getUser())
                        .orderDetail(detail)
                        .finalPrice(detail.getFinalPrice())
                        .percent(share.instructorPercent())
                        .amount(share.of(detail.getFinalPrice()))
                        .earnedAt(now)
                        .build())
                .filter(earning -> earning.getAmount() > 0)
                .toList();
        earningRepository.saveAll(earnings);
    }
}
