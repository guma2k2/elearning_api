package com.backend.elearning.payment.internal;

import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.payment.internal.PaymentConstant.VNPayParam;
import com.backend.elearning.payment.model.Payment;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Asks VNPay for the outcome of a payment.
 *
 * @see <a href="https://sandbox.vnpayment.vn/apis/docs/truy-van-hoan-tien/querydr&refund.html">VNPay's querydr API</a>
 */
@Slf4j
@Component
public class VNPayQueryClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final String COMMAND = "querydr";
    /** VNPay requires the address of this server, which the server does not know. */
    private static final String SERVER_IP_ADDRESS = "127.0.0.1";

    private static final List<String> SIGNED_ANSWER_PARAMS = List.of(
            "vnp_ResponseId",
            VNPayParam.COMMAND,
            VNPayParam.RESPONSE_CODE,
            "vnp_Message",
            VNPayParam.TMN_CODE,
            VNPayParam.TXN_REF,
            VNPayParam.AMOUNT,
            VNPayParam.BANK_CODE,
            VNPayParam.PAY_DATE,
            "vnp_TransactionNo",
            "vnp_TransactionType",
            VNPayParam.TRANSACTION_STATUS,
            VNPayParam.ORDER_INFO,
            "vnp_PromotionCode",
            "vnp_PromotionAmount");

    private final RestClient restClient;
    private final VNPayConfig vnPayConfig;
    private final VietnamClock clock;

    public VNPayQueryClient(RestClient.Builder builder, VNPayConfig vnPayConfig, VietnamClock clock) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory();
        requestFactory.setReadTimeout(TIMEOUT);
        this.restClient = builder.requestFactory(requestFactory).build();
        this.vnPayConfig = vnPayConfig;
        this.clock = clock;
    }

    /** Returns an empty map when there is no answer that can be trusted. */
    public Map<String, String> query(Payment payment) {
        Map<String, String> answer;
        try {
            answer = restClient
                    .post()
                    .uri(vnPayConfig.getQueryUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(createRequest(payment))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (RestClientException exception) {
            log.warn("VNPay did not answer about payment {}: {}", payment.getId(), exception.getMessage());
            return Map.of();
        }
        if (answer == null || !isTrusted(answer, payment)) {
            log.warn("Ignored an answer from VNPay about payment {}, it is not signed for it", payment.getId());
            return Map.of();
        }
        return answer;
    }

    private Map<String, String> createRequest(Payment payment) {
        // The signature needs exactly this order.
        Map<String, String> request = new LinkedHashMap<>();
        request.put("vnp_RequestId", UUID.randomUUID().toString().replace("-", ""));
        request.put(VNPayParam.VERSION, vnPayConfig.getVnp_Version());
        request.put(VNPayParam.COMMAND, COMMAND);
        request.put(VNPayParam.TMN_CODE, vnPayConfig.getVnp_TmnCode());
        request.put(VNPayParam.TXN_REF, payment.getTxnRef());
        request.put("vnp_TransactionDate", payment.getLinkCreatedAt().format(VNPayConfig.TIME_FORMAT));
        request.put(VNPayParam.CREATE_DATE, clock.now().format(VNPayConfig.TIME_FORMAT));
        request.put(VNPayParam.IP_ADDRESS, SERVER_IP_ADDRESS);
        request.put(VNPayParam.ORDER_INFO, VNPayConfig.orderInfo(payment));
        request.put(VNPayParam.SECURE_HASH, sign(String.join("|", request.values())));
        return request;
    }

    private boolean isTrusted(Map<String, String> answer, Payment payment) {
        String signedData = SIGNED_ANSWER_PARAMS.stream()
                .map(param -> answer.get(param) == null ? "" : answer.get(param))
                .collect(Collectors.joining("|"));
        return VNPayUtils.isSameHash(sign(signedData), answer.get(VNPayParam.SECURE_HASH))
                && vnPayConfig.getVnp_TmnCode().equals(answer.get(VNPayParam.TMN_CODE))
                && payment.getTxnRef().equals(answer.get(VNPayParam.TXN_REF));
    }

    private String sign(String data) {
        return VNPayUtils.hmacSHA512(vnPayConfig.getSecretKey(), data);
    }
}
