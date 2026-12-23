package com.backend.elearning.service;

import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.api.PaymentFailedEvent;
import com.backend.elearning.payment.internal.PaymentRepository;
import com.backend.elearning.payment.internal.PaymentServiceImpl;
import com.backend.elearning.payment.internal.VNPayConfig;
import com.backend.elearning.payment.internal.VNPayUtils;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentConfirmation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final String SECRET = "test-secret";
    private static final String TMN_CODE = "TESTTMN";
    private static final String TXN_REF = "txn1";
    private static final String STUDENT_EMAIL = "student@example.com";

    @Mock
    private VNPayConfig vnPayConfig;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private PaymentServiceImpl paymentService;
    private Payment payment;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentServiceImpl(vnPayConfig, paymentRepository, eventPublisher);
        payment = Payment.builder()
                .id(1L)
                .orderId(42L)
                .studentEmail(STUDENT_EMAIL)
                .amount(200_000L)
                .txnRef(TXN_REF)
                .status(EPaymentStatus.PENDING)
                .build();
        lenient().when(vnPayConfig.getSecretKey()).thenReturn(SECRET);
        lenient().when(vnPayConfig.getVnp_TmnCode()).thenReturn(TMN_CODE);
    }

    @Test
    void confirmPayment_completesPaymentAndPublishesStoredEmail_whenSignedAndPaid() {
        when(paymentRepository.findByTxnRef(TXN_REF)).thenReturn(Optional.of(payment));

        PaymentConfirmation result = paymentService.confirmPayment(signedParams("20000000", "00"));

        assertThat(result).isEqualTo(PaymentConfirmation.COMPLETED);
        assertThat(payment.getStatus()).isEqualTo(EPaymentStatus.COMPLETED);
        assertThat(payment.getPayDate()).isNotNull();
        verify(eventPublisher).publishEvent(new PaymentCompletedEvent(42L, STUDENT_EMAIL, 200_000L));
    }

    @Test
    void confirmPayment_rejects_whenParametersChangedAfterSigning() {
        Map<String, String> params = signedParams("20000000", "24");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_TransactionStatus", "00");

        assertThat(paymentService.confirmPayment(params)).isEqualTo(PaymentConfirmation.INVALID_SIGNATURE);
        verifyNoInteractions(paymentRepository, eventPublisher);
    }

    @Test
    void confirmPayment_rejects_whenSignatureIsMissingOrBlank() {
        Map<String, String> params = signedParams("20000000", "00");

        params.put("vnp_SecureHash", "");
        assertThat(paymentService.confirmPayment(params)).isEqualTo(PaymentConfirmation.INVALID_SIGNATURE);

        params.remove("vnp_SecureHash");
        assertThat(paymentService.confirmPayment(params)).isEqualTo(PaymentConfirmation.INVALID_SIGNATURE);
        verifyNoInteractions(paymentRepository, eventPublisher);
    }

    @Test
    void confirmPayment_rejects_whenSignedAmountDiffersFromStoredAmount() {
        when(paymentRepository.findByTxnRef(TXN_REF)).thenReturn(Optional.of(payment));

        assertThat(paymentService.confirmPayment(signedParams("100", "00")))
                .isEqualTo(PaymentConfirmation.AMOUNT_MISMATCH);
        assertThat(payment.getStatus()).isEqualTo(EPaymentStatus.PENDING);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void confirmPayment_publishesOnce_whenNotificationIsRepeated() {
        when(paymentRepository.findByTxnRef(TXN_REF)).thenReturn(Optional.of(payment));
        Map<String, String> params = signedParams("20000000", "00");

        paymentService.confirmPayment(params);

        assertThat(paymentService.confirmPayment(params)).isEqualTo(PaymentConfirmation.ALREADY_COMPLETED);
        verify(eventPublisher).publishEvent(any(PaymentCompletedEvent.class));
    }

    @Test
    void confirmPayment_marksPaymentFailed_whenTransactionWasNotSuccessful() {
        when(paymentRepository.findByTxnRef(TXN_REF)).thenReturn(Optional.of(payment));

        assertThat(paymentService.confirmPayment(signedParams("20000000", "24")))
                .isEqualTo(PaymentConfirmation.FAILED);
        assertThat(payment.getStatus()).isEqualTo(EPaymentStatus.FAILED);
        assertThat(payment.getPayDate()).isNull();
        verify(eventPublisher).publishEvent(new PaymentFailedEvent(42L));
        verify(eventPublisher, never()).publishEvent(any(PaymentCompletedEvent.class));
    }

    private Map<String, String> signedParams(String amount, String resultCode) {
        Map<String, String> params = new HashMap<>();
        params.put("vnp_TmnCode", TMN_CODE);
        params.put("vnp_TxnRef", TXN_REF);
        params.put("vnp_Amount", amount);
        params.put("vnp_OrderInfo", "42");
        params.put("vnp_PayDate", "20261223101500");
        params.put("vnp_ResponseCode", resultCode);
        params.put("vnp_TransactionStatus", resultCode);
        params.put("vnp_SecureHash", VNPayUtils.hmacSHA512(SECRET, VNPayUtils.getPaymentURL(params, false)));
        return params;
    }
}
