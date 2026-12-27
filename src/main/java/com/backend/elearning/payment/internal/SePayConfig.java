package com.backend.elearning.payment.internal;

import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.SePayQrVM;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class SePayConfig {

    private static final String KEY_TYPE = "Apikey ";

    private final byte[] authorization;
    private final String qrUrl;
    private final String bank;
    private final String accountName;

    @Getter
    private final String accountNumber;

    public SePayConfig(
            @Value("${payment.sePay.apiKey}") String apiKey,
            @Value("${payment.sePay.qrUrl}") String qrUrl,
            @Value("${payment.sePay.bank}") String bank,
            @Value("${payment.sePay.accountNumber}") String accountNumber,
            @Value("${payment.sePay.accountName}") String accountName) {
        // With an empty key, anyone could report a transfer.
        Assert.hasText(apiKey, "payment.sePay.apiKey must not be empty");
        this.authorization = (KEY_TYPE + apiKey).getBytes(StandardCharsets.UTF_8);
        this.qrUrl = qrUrl;
        this.bank = bank;
        this.accountNumber = accountNumber;
        this.accountName = accountName;
    }

    public boolean isAuthorized(String authorizationHeader) {
        return authorizationHeader != null
                && MessageDigest.isEqual(authorization, authorizationHeader.getBytes(StandardCharsets.UTF_8));
    }

    /** The student's browser loads the image. The server only builds its link. */
    public SePayQrVM toQr(Payment payment) {
        String imageUrl = UriComponentsBuilder.fromUriString(qrUrl)
                .queryParam("acc", accountNumber)
                .queryParam("bank", bank)
                .queryParam("amount", payment.getAmount())
                .queryParam("des", payment.getPaymentCode())
                .encode()
                .toUriString();
        return new SePayQrVM(
                imageUrl,
                bank,
                accountNumber,
                accountName,
                payment.getAmount(),
                payment.getPaymentCode(),
                DateTimeUtils.convertLocalDateTimeToString(payment.getExpiresAt()));
    }
}
