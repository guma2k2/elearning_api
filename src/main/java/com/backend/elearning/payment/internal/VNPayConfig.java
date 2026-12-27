package com.backend.elearning.payment.internal;

import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.payment.internal.PaymentConstant.VNPayParam;
import com.backend.elearning.payment.model.Payment;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class VNPayConfig {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern(DateTimeUtils.PATTERN_PAYMENT);

    private final VietnamClock clock;

    @Getter
    @Value("${payment.vnPay.url}")
    private String vnp_PayUrl;

    @Value("${payment.vnPay.returnUrl}")
    private String vnp_ReturnUrl;

    @Getter
    @Value("${payment.vnPay.tmnCode}")
    private String vnp_TmnCode;

    @Getter
    @Value("${payment.vnPay.secretKey}")
    private String secretKey;

    @Value("${payment.vnPay.version}")
    private String vnp_Version;

    @Value("${payment.vnPay.command}")
    private String vnp_Command;

    @Value("${payment.vnPay.orderType}")
    private String orderType;

    public Map<String, String> getVNPayConfig(Payment payment) {
        Map<String, String> vnpParamsMap = new HashMap<>();
        vnpParamsMap.put("vnp_Version", this.vnp_Version);
        vnpParamsMap.put("vnp_Command", this.vnp_Command);
        vnpParamsMap.put(VNPayParam.TMN_CODE, this.vnp_TmnCode);
        vnpParamsMap.put("vnp_CurrCode", "VND");
        vnpParamsMap.put(VNPayParam.TXN_REF, payment.getTxnRef());
        vnpParamsMap.put(VNPayParam.AMOUNT, String.valueOf(payment.getAmount() * PaymentConstant.AMOUNT_MULTIPLIER));
        // VNPay allows no special characters here.
        vnpParamsMap.put(VNPayParam.ORDER_INFO, payment.getOrderId().toString().replace("-", ""));
        vnpParamsMap.put("vnp_OrderType", this.orderType);
        vnpParamsMap.put("vnp_Locale", "vn");
        vnpParamsMap.put("vnp_ReturnUrl", this.vnp_ReturnUrl);
        vnpParamsMap.put("vnp_CreateDate", clock.now().format(TIME_FORMAT));
        vnpParamsMap.put("vnp_ExpireDate", payment.getExpiresAt().format(TIME_FORMAT));
        return vnpParamsMap;
    }
}
