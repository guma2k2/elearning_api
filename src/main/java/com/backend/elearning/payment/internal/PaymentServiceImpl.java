package com.backend.elearning.payment.internal;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentPostVM;
import com.backend.elearning.payment.model.PaymentRequestVM;
import com.backend.elearning.payment.model.PaymentVM;
import com.backend.elearning.payment.service.PaymentService;

import com.backend.elearning.payment.internal.VNPayConfig;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.api.PaymentStatisticDto;
import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.payment.internal.VNPayUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final VNPayConfig vnPayConfig;
    private final PaymentRepository paymentRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public PaymentVM.VNPayResponse createVNPayPayment(PaymentRequestVM request, HttpServletRequest httpServletRequest) {
        long amount = request.amount() * 100L;
        String bankCode = request.bankCode();
        Map<String, String> vnpParamsMap = vnPayConfig.getVNPayConfig(request);
        vnpParamsMap.put("vnp_Amount", String.valueOf(amount));
        if (bankCode != null && !bankCode.isEmpty()) {
            vnpParamsMap.put("vnp_BankCode", bankCode);
        }
        vnpParamsMap.put("vnp_IpAddr", VNPayUtils.getIpAddress(httpServletRequest));
        String queryUrl = VNPayUtils.getPaymentURL(vnpParamsMap, true);
        String hashData = VNPayUtils.getPaymentURL(vnpParamsMap, false);
        queryUrl += "&vnp_SecureHash=" + VNPayUtils.hmacSHA512(vnPayConfig.getSecretKey(), hashData);
        String paymentUrl = vnPayConfig.getVnp_PayUrl() + "?" + queryUrl;
        return PaymentVM.VNPayResponse.builder()
                .code("ok")
                .message("success")
                .paymentUrl(paymentUrl)
                .build();
    }

    @Override
    public PaymentVM.VNPayResponse createVNPayPaymentMobile(PaymentRequestVM request, HttpServletRequest httpServletRequest) {
        long amount = request.amount() * 100L;
        String bankCode = request.bankCode();
        Map<String, String> vnpParamsMap = vnPayConfig.getVNPayConfigForAndroid(request);
        vnpParamsMap.put("vnp_Amount", String.valueOf(amount));
        if (bankCode != null && !bankCode.isEmpty()) {
            vnpParamsMap.put("vnp_BankCode", bankCode);
        }
        vnpParamsMap.put("vnp_IpAddr", VNPayUtils.getIpAddress(httpServletRequest));
        String queryUrl = VNPayUtils.getPaymentURL(vnpParamsMap, true);
        String hashData = VNPayUtils.getPaymentURL(vnpParamsMap, false);
        queryUrl += "&vnp_SecureHash=" + VNPayUtils.hmacSHA512(vnPayConfig.getSecretKey(), hashData);
        String paymentUrl = vnPayConfig.getVnp_PayUrl() + "?" + queryUrl;
        return PaymentVM.VNPayResponse.builder()
                .code("ok")
                .message("success")
                .paymentUrl(paymentUrl)
                .build();
    }

    @Override
    @Transactional
    public void savePayment(PaymentPostVM request) {
        Payment payment = Payment.builder()
                .bankTranNo(request.bankTranNo())
                .payDate(DateTimeUtils.convertStringToLocalDateTime(request.payDate(), DateTimeUtils.PAYMENT_TYPE))
                .amount(request.amount())
                .cardType(request.cardType())
                .bankCode(request.bankCode())
                .orderId(request.orderId())
                .build();
        paymentRepository.save(payment);

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String studentEmail = authentication != null ? authentication.getName() : null;
        eventPublisher.publishEvent(new PaymentCompletedEvent(request.orderId(), studentEmail, request.amount()));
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
