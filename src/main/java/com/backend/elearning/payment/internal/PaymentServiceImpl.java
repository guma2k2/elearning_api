package com.backend.elearning.payment.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.api.PaymentFailedEvent;
import com.backend.elearning.payment.api.PaymentStatisticDto;
import com.backend.elearning.payment.internal.PaymentConstant.VNPayParam;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentConfirmation;
import com.backend.elearning.payment.model.PaymentRequestVM;
import com.backend.elearning.payment.model.PaymentVM;
import com.backend.elearning.payment.model.RefundVM;
import com.backend.elearning.payment.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

    @Override
    @Transactional
    public void createPayment(Long orderId, String studentEmail, long amount) {
        LocalDateTime now = clock.now();
        boolean nothingToPay = amount == 0;
        paymentRepository.save(Payment.builder()
                .orderId(orderId)
                .studentEmail(studentEmail)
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
    public List<Long> findExpiredOrderIds() {
        return paymentRepository.findExpiredOrderIds(clock.now());
    }

    @Override
    @Transactional
    public Set<Long> findPaidOrderIdsForUpdate(Collection<Long> orderIds) {
        return paymentRepository.findByOrderIdInOrderById(orderIds).stream()
                .filter(payment -> payment.getStatus() == EPaymentStatus.COMPLETED)
                .map(Payment::getOrderId)
                .collect(Collectors.toSet());
    }

    @Override
    @Transactional
    public void cancelPendingPayments(Collection<Long> orderIds) {
        paymentRepository.findByOrderIdInOrderById(orderIds).stream()
                .filter(payment -> payment.getStatus() == EPaymentStatus.PENDING)
                .forEach(payment -> payment.setStatus(EPaymentStatus.FAILED));
    }

    @Override
    @Transactional
    public void recordRefund(Long orderId, long amount) {
        paymentRepository
                .findByOrderIdInOrderById(List.of(orderId))
                .forEach(payment -> payment.setRefundAmount(amount));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RefundVM> getWaitingRefunds(int pageNum, int pageSize) {
        Page<Payment> payments = paymentRepository.findByRefundAmountNotNullAndRefundedAtNullOrderByPayDateAscIdAsc(
                PageRequest.of(pageNum, pageSize));
        return PageResponse.from(payments, payments.map(RefundVM::fromModel).getContent());
    }

    @Override
    @Transactional
    public void markRefunded(Long paymentId) {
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
    public PaymentVM.VNPayResponse createVNPayPayment(PaymentRequestVM request, HttpServletRequest httpServletRequest) {
        Payment payment = paymentRepository
                .findByOrderIdAndStudentEmail(request.orderId(), SecurityUtils.currentUserEmail())
                .orElseThrow(() -> new ApplicationException(ErrorCode.PAYMENT_NOT_FOUND, request.orderId()));
        if (payment.getStatus() != EPaymentStatus.COMPLETED && isExpired(payment)) {
            throw new ApplicationException(ErrorCode.ORDER_EXPIRED, request.orderId());
        }
        if (payment.getStatus() != EPaymentStatus.PENDING) {
            throw new ApplicationException(ErrorCode.PAYMENT_ALREADY_PROCESSED, request.orderId());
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
        if (!paid) {
            if (payment.getStatus() == EPaymentStatus.PENDING) {
                payment.setStatus(EPaymentStatus.FAILED);
                paymentRepository.save(payment);
                eventPublisher.publishEvent(new PaymentFailedEvent(payment.getOrderId()));
            }
            return PaymentConfirmation.FAILED;
        }

        payment.setStatus(EPaymentStatus.COMPLETED);
        payment.setBankCode(vnpParams.get(VNPayParam.BANK_CODE));
        payment.setBankTranNo(vnpParams.get(VNPayParam.BANK_TRAN_NO));
        payment.setCardType(vnpParams.get(VNPayParam.CARD_TYPE));
        payment.setPayDate(DateTimeUtils.convertStringToLocalDateTime(
                vnpParams.get(VNPayParam.PAY_DATE), DateTimeUtils.PAYMENT_TYPE));
        paymentRepository.save(payment);
        eventPublisher.publishEvent(new PaymentCompletedEvent(payment.getOrderId(), payment.getAmount()));
        return PaymentConfirmation.COMPLETED;
    }

    private boolean hasValidSignature(Map<String, String> vnpParams) {
        String receivedHash = vnpParams.get(VNPayParam.SECURE_HASH);
        if (receivedHash == null) {
            return false;
        }
        Map<String, String> signedParams = vnpParams.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(VNPayParam.PREFIX))
                .filter(entry -> !VNPayParam.SECURE_HASH.equals(entry.getKey())
                        && !VNPayParam.SECURE_HASH_TYPE.equals(entry.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        String expectedHash =
                VNPayUtils.hmacSHA512(vnPayConfig.getSecretKey(), VNPayUtils.getPaymentURL(signedParams, false));
        return MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                receivedHash.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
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
