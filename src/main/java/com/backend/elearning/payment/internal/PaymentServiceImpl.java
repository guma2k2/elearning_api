package com.backend.elearning.payment.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.api.PaymentFailedEvent;
import com.backend.elearning.payment.api.PaymentStatisticDto;
import com.backend.elearning.payment.internal.PaymentConstant.VNPayParam;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentConfirmation;
import com.backend.elearning.payment.model.PaymentRequestVM;
import com.backend.elearning.payment.model.PaymentVM;
import com.backend.elearning.payment.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final VNPayConfig vnPayConfig;
    private final PaymentRepository paymentRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public void createPendingPayment(Long orderId, String studentEmail, long amount) {
        Payment payment = Payment.builder()
                .orderId(orderId)
                .studentEmail(studentEmail)
                .amount(amount)
                .status(EPaymentStatus.PENDING)
                .txnRef(UUID.randomUUID().toString().replace("-", ""))
                .build();
        paymentRepository.save(payment);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentVM.VNPayResponse createVNPayPayment(PaymentRequestVM request, HttpServletRequest httpServletRequest) {
        Payment payment = paymentRepository
                .findByOrderIdAndStudentEmail(request.orderId(), SecurityUtils.currentUserEmail())
                .orElseThrow(() -> new ApplicationException(ErrorCode.PAYMENT_NOT_FOUND, request.orderId()));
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

    @Override
    @Transactional
    public PaymentConfirmation confirmPayment(Map<String, String> vnpParams) {
        if (!hasValidSignature(vnpParams)
                || !vnPayConfig.getVnp_TmnCode().equals(vnpParams.get(VNPayParam.TMN_CODE))) {
            return PaymentConfirmation.INVALID_SIGNATURE;
        }
        return paymentRepository.findByTxnRef(vnpParams.get(VNPayParam.TXN_REF))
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
        eventPublisher.publishEvent(
                new PaymentCompletedEvent(payment.getOrderId(), payment.getStudentEmail(), payment.getAmount()));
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
        String expectedHash = VNPayUtils.hmacSHA512(
                vnPayConfig.getSecretKey(), VNPayUtils.getPaymentURL(signedParams, false));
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
