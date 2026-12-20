package com.backend.elearning.payment.service;
import com.backend.elearning.payment.api.PaymentStatisticDto;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentPostVM;
import com.backend.elearning.payment.model.PaymentRequestVM;
import com.backend.elearning.payment.model.PaymentVM;

import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

public interface PaymentService {
    PaymentVM.VNPayResponse createVNPayPayment(PaymentRequestVM request, HttpServletRequest httpServletRequest);

    PaymentVM.VNPayResponse createVNPayPaymentMobile(PaymentRequestVM request, HttpServletRequest httpServletRequest);


    void savePayment(PaymentPostVM request);

    List<PaymentStatisticDto> findStatisticByYear(int year);

    List<PaymentStatisticDto> findStatisticByMonthAndYear(int month, int year);
}
