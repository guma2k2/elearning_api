package com.backend.elearning.payment.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Response body defined by VNPay's IPN contract, so it uses neither ApiResponse nor snake_case. */
public record VNPayIpnResponse(
        @JsonProperty("RspCode") String code,
        @JsonProperty("Message") String message) {
    /** Tells VNPay to report the result again later. */
    public static final VNPayIpnResponse UNKNOWN_ERROR = new VNPayIpnResponse("99", "Unknown error");

    public static VNPayIpnResponse from(PaymentConfirmation confirmation) {
        return new VNPayIpnResponse(confirmation.getIpnCode(), confirmation.getIpnMessage());
    }
}
