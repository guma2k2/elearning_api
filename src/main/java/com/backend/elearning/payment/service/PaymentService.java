package com.backend.elearning.payment.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.payment.api.PaymentStatisticDto;
import com.backend.elearning.payment.model.EReviewDecision;
import com.backend.elearning.payment.model.PaymentConfirmation;
import com.backend.elearning.payment.model.PaymentRequestVM;
import com.backend.elearning.payment.model.PaymentReviewVM;
import com.backend.elearning.payment.model.PaymentVM;
import com.backend.elearning.payment.model.RefundVM;
import com.backend.elearning.payment.model.SePayQrVM;
import com.backend.elearning.payment.model.SePayRequestVM;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface PaymentService {
    /** An amount of 0 is completed at once. Anything else has to be paid within 15 minutes. */
    void createPayment(UUID orderId, Long studentId, long amount);

    /** Returns the orders that can no longer be paid, but whose payment is still open. */
    List<UUID> findExpiredOrderIds();

    /** Until the current transaction ends, none of these payments can be confirmed. */
    Set<UUID> findPaidOrderIdsForUpdate(Collection<UUID> orderIds);

    void cancelPendingPayments(Collection<UUID> orderIds);

    /** Marks this part of the payment as money that an admin has to pay back. */
    void recordRefund(UUID orderId, long amount);

    PageResponse<RefundVM> getWaitingRefunds(int pageNum, int pageSize);

    void markRefunded(UUID paymentId);

    PageResponse<PaymentReviewVM> getWaitingReviews(int pageNum, int pageSize);

    void decideReview(UUID paymentId, EReviewDecision decision);

    boolean isUnderReview(UUID orderId);

    /**
     * Uses VNPay's answer about a payment without a result.
     *
     * @param answer empty when VNPay gave no answer that can be trusted
     */
    void applyCheck(UUID paymentId, Map<String, String> answer);

    PaymentVM.VNPayResponse createVNPayPayment(PaymentRequestVM request, HttpServletRequest httpServletRequest);

    /** Returns the same payment code each time. */
    SePayQrVM createSePayPayment(SePayRequestVM request);

    PaymentConfirmation confirmPayment(Map<String, String> vnpParams);

    List<PaymentStatisticDto> findStatisticByYear(int year);

    List<PaymentStatisticDto> findStatisticByMonthAndYear(int month, int year);
}
