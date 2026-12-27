package com.backend.elearning.payment.internal;

import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.service.PaymentService;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Asks VNPay about payments whose result never arrived, so that no paid money is missed. */
@Slf4j
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentReconciliation {

    PaymentRepository paymentRepository;
    PaymentService paymentService;
    VNPayQueryClient vnPayQueryClient;
    VietnamClock clock;
    AtomicBoolean running = new AtomicBoolean();

    /** Uses its own thread, because slow answers from VNPay would hold up the other jobs. */
    @Scheduled(
            fixedDelayString = "${payment-reconciliation.interval}",
            initialDelayString = "${payment-reconciliation.interval}")
    public void start() {
        if (running.compareAndSet(false, true)) {
            Thread.ofVirtual().name("payment-reconciliation").start(() -> {
                try {
                    checkPayments();
                } catch (RuntimeException exception) {
                    log.error("Could not reconcile payments", exception);
                } finally {
                    running.set(false);
                }
            });
        }
    }

    public void checkPayments() {
        LocalDateTime now = clock.now();
        for (Payment payment :
                paymentRepository.findWithoutResult(now, now.minus(PaymentConstant.TIME_BETWEEN_CHECKS))) {
            try {
                // No transaction is open while VNPay is asked.
                paymentService.applyCheck(payment.getId(), vnPayQueryClient.query(payment));
            } catch (RuntimeException exception) {
                // The other payments must still be checked. This one is tried again in the next run.
                log.error("Could not reconcile payment {}", payment.getId(), exception);
            }
        }
    }
}
