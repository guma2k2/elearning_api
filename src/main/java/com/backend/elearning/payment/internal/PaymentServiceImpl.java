package com.backend.elearning.payment.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.api.PaymentFailedEvent;
import com.backend.elearning.payment.api.PaymentReviewEvent;
import com.backend.elearning.payment.api.PaymentStatisticDto;
import com.backend.elearning.payment.internal.PaymentConstant.VNPayParam;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.EReviewDecision;
import com.backend.elearning.payment.model.EReviewReason;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentConfirmation;
import com.backend.elearning.payment.model.PaymentRequestVM;
import com.backend.elearning.payment.model.PaymentReviewVM;
import com.backend.elearning.payment.model.PaymentVM;
import com.backend.elearning.payment.model.RefundVM;
import com.backend.elearning.payment.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final VNPayConfig vnPayConfig;
    private final PaymentRepository paymentRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final VietnamClock clock;
    private final UserService userService;
    private final StudentService studentService;

    @Override
    @Transactional
    public void createPayment(UUID orderId, Long studentId, long amount) {
        LocalDateTime now = clock.now();
        boolean nothingToPay = amount == 0;
        paymentRepository.save(Payment.builder()
                .orderId(orderId)
                .studentId(studentId)
                .amount(amount)
                .status(nothingToPay ? EPaymentStatus.COMPLETED : EPaymentStatus.PENDING)
                .payDate(nothingToPay ? now : null)
                .expiresAt(nothingToPay ? null : now.plus(PaymentConstant.TIME_TO_PAY))
                .txnRef(UUID.randomUUID().toString().replace("-", ""))
                .build());
        if (nothingToPay) {
            eventPublisher.publishEvent(new PaymentCompletedEvent(orderId, amount));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> findExpiredOrderIds() {
        return paymentRepository.findExpiredOrderIds(clock.now());
    }

    @Override
    @Transactional
    public Set<UUID> findPaidOrderIdsForUpdate(Collection<UUID> orderIds) {
        return paymentRepository.findByOrderIdInOrderById(orderIds).stream()
                .filter(payment -> payment.getStatus() == EPaymentStatus.COMPLETED)
                .map(Payment::getOrderId)
                .collect(Collectors.toSet());
    }

    @Override
    @Transactional
    public void cancelPendingPayments(Collection<UUID> orderIds) {
        paymentRepository.findByOrderIdInOrderById(orderIds).stream()
                .filter(payment -> payment.getStatus() == EPaymentStatus.PENDING)
                .forEach(payment -> payment.setStatus(EPaymentStatus.FAILED));
    }

    @Override
    @Transactional
    public void recordRefund(UUID orderId, long amount) {
        paymentRepository
                .findByOrderIdInOrderById(List.of(orderId))
                .forEach(payment -> payment.setRefundAmount(amount));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RefundVM> getWaitingRefunds(int pageNum, int pageSize) {
        Page<Payment> payments = paymentRepository.findByRefundAmountNotNullAndRefundedAtNullOrderByPayDateAscIdAsc(
                PageRequest.of(pageNum, pageSize));
        Map<Long, String> emails = findEmails(payments);
        return PageResponse.from(
                payments,
                payments.map(payment -> RefundVM.fromModel(payment, emails.get(payment.getStudentId())))
                        .getContent());
    }

    @Override
    @Transactional
    public void markRefunded(UUID paymentId) {
        Payment payment = paymentRepository
                .findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.PAYMENT_NOT_FOUND, paymentId));
        if (payment.getRefundAmount() == null) {
            throw new ApplicationException(ErrorCode.PAYMENT_NOT_REFUNDABLE, paymentId);
        }
        if (payment.getRefundedAt() == null) {
            payment.setRefundedAt(LocalDateTime.now());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PaymentReviewVM> getWaitingReviews(int pageNum, int pageSize) {
        Page<Payment> payments = paymentRepository.findUnderReview(PageRequest.of(pageNum, pageSize));
        Map<Long, String> emails = findEmails(payments);
        return PageResponse.from(
                payments,
                payments.map(payment -> PaymentReviewVM.fromModel(payment, emails.get(payment.getStudentId())))
                        .getContent());
    }

    private Map<Long, String> findEmails(Page<Payment> payments) {
        return studentService.findEmails(payments.map(Payment::getStudentId).toSet());
    }

    @Override
    @Transactional
    public void decideReview(UUID paymentId, EReviewDecision decision) {
        Payment payment = paymentRepository
                .findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.PAYMENT_NOT_FOUND, paymentId));
        if (!payment.isUnderReview()) {
            throw new ApplicationException(ErrorCode.PAYMENT_NOT_IN_REVIEW, paymentId);
        }
        payment.setReviewedAt(clock.now());
        payment.setReviewedBy(
                userService.getByEmail(SecurityUtils.currentUserEmail()).getId());
        switch (decision) {
            case ACCEPT -> complete(payment, clock.now());
            case CLOSE -> eventPublisher.publishEvent(new PaymentReviewEvent(payment.getOrderId()));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isUnderReview(UUID orderId) {
        return paymentRepository.findByOrderId(orderId).stream().anyMatch(Payment::isUnderReview);
    }

    @Override
    @Transactional
    public PaymentVM.VNPayResponse createVNPayPayment(PaymentRequestVM request, HttpServletRequest httpServletRequest) {
        Payment payment = studentService
                .findEntityByEmail(SecurityUtils.currentUserEmail())
                .map(Student::getId)
                .flatMap(studentId -> paymentRepository.findByOrderIdAndStudentId(request.orderId(), studentId))
                .orElseThrow(() -> new ApplicationException(ErrorCode.PAYMENT_NOT_FOUND, request.orderId()));
        if (payment.getStatus() != EPaymentStatus.COMPLETED && isExpired(payment)) {
            throw new ApplicationException(ErrorCode.ORDER_EXPIRED, request.orderId());
        }
        if (payment.getStatus() != EPaymentStatus.PENDING) {
            throw new ApplicationException(ErrorCode.PAYMENT_ALREADY_PROCESSED, request.orderId());
        }

        // Later links repeat this time, so VNPay can be asked about all of them at once.
        if (payment.getLinkCreatedAt() == null) {
            payment.setLinkCreatedAt(clock.now());
        }
        String bankCode = request.bankCode();
        Map<String, String> vnpParamsMap = vnPayConfig.getVNPayConfig(payment);
        if (bankCode != null && !bankCode.isEmpty()) {
            vnpParamsMap.put(VNPayParam.BANK_CODE, bankCode);
        }
        vnpParamsMap.put(VNPayParam.IP_ADDRESS, VNPayUtils.getIpAddress(httpServletRequest));
        String queryUrl = VNPayUtils.getPaymentURL(vnpParamsMap, true);
        String hashData = VNPayUtils.getPaymentURL(vnpParamsMap, false);
        queryUrl += "&" + VNPayParam.SECURE_HASH + "=" + VNPayUtils.hmacSHA512(vnPayConfig.getSecretKey(), hashData);
        String paymentUrl = vnPayConfig.getVnp_PayUrl() + "?" + queryUrl;
        return PaymentVM.VNPayResponse.builder()
                .code("ok")
                .message("success")
                .paymentUrl(paymentUrl)
                .build();
    }

    private boolean isExpired(Payment payment) {
        // Payments that were closed before orders could expire have no time.
        return payment.getExpiresAt() != null && !clock.now().isBefore(payment.getExpiresAt());
    }

    @Override
    @Transactional
    public PaymentConfirmation confirmPayment(Map<String, String> vnpParams) {
        if (!hasValidSignature(vnpParams) || !vnPayConfig.getVnp_TmnCode().equals(vnpParams.get(VNPayParam.TMN_CODE))) {
            return PaymentConfirmation.INVALID_SIGNATURE;
        }
        return paymentRepository
                .findByTxnRef(vnpParams.get(VNPayParam.TXN_REF))
                .map(payment -> applyResult(payment, vnpParams))
                .orElse(PaymentConfirmation.NOT_FOUND);
    }

    @Override
    @Transactional
    public void applyCheck(UUID paymentId, Map<String, String> answer) {
        Payment payment = paymentRepository
                .findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.PAYMENT_NOT_FOUND, paymentId));
        // The IPN or the callback can arrive while VNPay is being asked.
        if (payment.getResultAt() != null) {
            return;
        }
        payment.setLastCheckAt(clock.now());
        payment.setCheckCount(payment.getCheckCount() + 1);
        boolean lastCheck = payment.getCheckCount() >= PaymentConstant.MAX_CHECKS;

        String responseCode = answer.get(VNPayParam.RESPONSE_CODE);
        // Without a successful request, there is no transaction status.
        String status =
                PaymentConstant.SUCCESS_CODE.equals(responseCode) ? answer.get(VNPayParam.TRANSACTION_STATUS) : null;
        if (PaymentConstant.SUCCESS_CODE.equals(status)
                || PaymentConstant.REVERSED_CODE.equals(status)
                || PaymentConstant.SUSPECTED_FRAUD_CODE.equals(status)) {
            if (applyResult(payment, answer) == PaymentConfirmation.AMOUNT_MISMATCH) {
                startReview(payment, answer, EReviewReason.AMOUNT_MISMATCH);
            }
        } else if (PaymentConstant.NOT_FOUND_CODE.equals(responseCode)
                || PaymentConstant.FAILED_CODE.equals(status)
                || (lastCheck && PaymentConstant.NOT_FINISHED_CODE.equals(status))) {
            // Not paid. The order expires in its own job, if it is still open.
            payment.setResultAt(clock.now());
        } else if (lastCheck) {
            startReview(payment, answer, EReviewReason.NO_ANSWER);
        }
    }

    private PaymentConfirmation applyResult(Payment payment, Map<String, String> vnpParams) {
        String expectedAmount = String.valueOf(payment.getAmount() * PaymentConstant.AMOUNT_MULTIPLIER);
        if (!expectedAmount.equals(vnpParams.get(VNPayParam.AMOUNT))) {
            return PaymentConfirmation.AMOUNT_MISMATCH;
        }
        if (payment.getStatus() == EPaymentStatus.COMPLETED) {
            return PaymentConfirmation.ALREADY_COMPLETED;
        }

        boolean paid = PaymentConstant.SUCCESS_CODE.equals(vnpParams.get(VNPayParam.RESPONSE_CODE))
                && PaymentConstant.SUCCESS_CODE.equals(vnpParams.get(VNPayParam.TRANSACTION_STATUS));
        if (paid) {
            payment.setResultAt(clock.now());
            setBankDetails(payment, vnpParams);
            complete(payment, findPayDate(vnpParams));
            return PaymentConfirmation.COMPLETED;
        }
        if (payment.isUnderReview()) {
            return PaymentConfirmation.UNDER_REVIEW;
        }

        Optional<EReviewReason> reviewReason = findReviewReason(vnpParams);
        // An admin's decision is final, unless VNPay reports a success.
        if (reviewReason.isPresent() && payment.getReviewedAt() == null) {
            startReview(payment, vnpParams, reviewReason.get());
            return PaymentConfirmation.UNDER_REVIEW;
        }
        payment.setResultAt(clock.now());
        if (payment.getStatus() == EPaymentStatus.PENDING) {
            payment.setStatus(EPaymentStatus.FAILED);
            eventPublisher.publishEvent(new PaymentFailedEvent(payment.getOrderId()));
        }
        return PaymentConfirmation.FAILED;
    }

    private void startReview(Payment payment, Map<String, String> vnpParams, EReviewReason reason) {
        payment.setResultAt(clock.now());
        setBankDetails(payment, vnpParams);
        payment.setStatus(EPaymentStatus.FAILED);
        payment.setReviewReason(reason);
        eventPublisher.publishEvent(new PaymentReviewEvent(payment.getOrderId()));
    }

    private static Optional<EReviewReason> findReviewReason(Map<String, String> vnpParams) {
        String status = vnpParams.get(VNPayParam.TRANSACTION_STATUS);
        if (PaymentConstant.SUSPECTED_FRAUD_CODE.equals(status)
                || PaymentConstant.SUSPECTED_FRAUD_CODE.equals(vnpParams.get(VNPayParam.RESPONSE_CODE))) {
            return Optional.of(EReviewReason.SUSPECTED_FRAUD);
        }
        return PaymentConstant.REVERSED_CODE.equals(status) ? Optional.of(EReviewReason.REVERSED) : Optional.empty();
    }

    /** VNPay may leave out the time of the payment. */
    private LocalDateTime findPayDate(Map<String, String> vnpParams) {
        String payDate = vnpParams.get(VNPayParam.PAY_DATE);
        return payDate == null || payDate.isEmpty()
                ? clock.now()
                : DateTimeUtils.convertStringToLocalDateTime(payDate, DateTimeUtils.PAYMENT_TYPE);
    }

    private static void setBankDetails(Payment payment, Map<String, String> vnpParams) {
        payment.setBankCode(vnpParams.get(VNPayParam.BANK_CODE));
        payment.setBankTranNo(vnpParams.get(VNPayParam.BANK_TRAN_NO));
        payment.setCardType(vnpParams.get(VNPayParam.CARD_TYPE));
    }

    private void complete(Payment payment, LocalDateTime payDate) {
        payment.setStatus(EPaymentStatus.COMPLETED);
        payment.setPayDate(payDate);
        eventPublisher.publishEvent(new PaymentCompletedEvent(payment.getOrderId(), payment.getAmount()));
    }

    private boolean hasValidSignature(Map<String, String> vnpParams) {
        Map<String, String> signedParams = vnpParams.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(VNPayParam.PREFIX))
                .filter(entry -> !VNPayParam.SECURE_HASH.equals(entry.getKey())
                        && !VNPayParam.SECURE_HASH_TYPE.equals(entry.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        String expectedHash =
                VNPayUtils.hmacSHA512(vnPayConfig.getSecretKey(), VNPayUtils.getPaymentURL(signedParams, false));
        return VNPayUtils.isSameHash(expectedHash, vnpParams.get(VNPayParam.SECURE_HASH));
    }

    @Override
    public List<PaymentStatisticDto> findStatisticByYear(int year) {
        return paymentRepository.findByYear(year);
    }

    @Override
    public List<PaymentStatisticDto> findStatisticByMonthAndYear(int month, int year) {
        return paymentRepository.findByMonthAndYear(month, year);
    }
}
