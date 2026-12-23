package com.backend.elearning.payment.service;
import com.backend.elearning.payment.api.PaymentStatisticDto;
import com.backend.elearning.payment.model.PaymentConfirmation;
import com.backend.elearning.payment.model.PaymentRequestVM;
import com.backend.elearning.payment.model.PaymentVM;

import jakarta.servlet.http.HttpServletRequest;

import java.util.List;
import java.util.Map;

public interface PaymentService {
    void createPendingPayment(Long orderId, String studentEmail, long amount);

    PaymentVM.VNPayResponse createVNPayPayment(PaymentRequestVM request, HttpServletRequest httpServletRequest);

    PaymentConfirmation confirmPayment(Map<String, String> vnpParams);

    List<PaymentStatisticDto> findStatisticByYear(int year);

    List<PaymentStatisticDto> findStatisticByMonthAndYear(int month, int year);
}
