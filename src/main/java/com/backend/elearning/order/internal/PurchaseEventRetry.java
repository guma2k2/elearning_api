package com.backend.elearning.order.internal;

import com.backend.elearning.order.api.OrderCompletedEvent;
import com.backend.elearning.payment.api.BankTransferReceivedEvent;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.api.PaymentFailedEvent;
import com.backend.elearning.payment.api.PaymentReviewEvent;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.AbandonPolicy.Decision;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the steps after a payment again when they failed, so a student who paid gets the course.
 *
 * <p>Other events are left out on purpose: retrying the welcome email of a social login would replace a password that
 * the student may already use.
 */
@Slf4j
@Component
public class PurchaseEventRetry {

    private final FailedEventPublications failedEvents;
    private final int maxAttempts;

    public PurchaseEventRetry(
            FailedEventPublications failedEvents, @Value("${purchase-retry.max-attempts}") int maxAttempts) {
        this.failedEvents = failedEvents;
        this.maxAttempts = maxAttempts;
    }

    @Scheduled(fixedDelayString = "${purchase-retry.interval}", initialDelayString = "${purchase-retry.interval}")
    public void retryFailedEvents() {
        List<EventPublication> exhausted = new ArrayList<>();
        failedEvents.resubmit(ResubmissionOptions.defaults()
                // The batch is read before the filter, so a smaller one could hold only failed emails.
                .withBatchSize(Integer.MAX_VALUE)
                .withFilter(publication -> {
                    if (!isPurchase(publication)) {
                        return false;
                    }
                    if (publication.getCompletionAttempts() < maxAttempts) {
                        return true;
                    }
                    exhausted.add(publication);
                    return false;
                }));
        if (!exhausted.isEmpty()) {
            exhausted.forEach(publication -> log.error(
                    "Gave up on {} after {} attempts, it needs to be handled by hand",
                    publication.getEvent(),
                    publication.getCompletionAttempts()));
            failedEvents.applyAbandonPolicy(
                    publication -> isPurchase(publication) && publication.getCompletionAttempts() >= maxAttempts
                            ? Decision.ABANDON
                            : Decision.RETAIN);
        }
    }

    private static boolean isPurchase(EventPublication publication) {
        return switch (publication.getEvent()) {
            case BankTransferReceivedEvent _,
                    PaymentCompletedEvent _,
                    PaymentFailedEvent _,
                    PaymentReviewEvent _,
                    OrderCompletedEvent _ -> true;
            default -> false;
        };
    }
}
