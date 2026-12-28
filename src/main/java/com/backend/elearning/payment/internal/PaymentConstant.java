package com.backend.elearning.payment.internal;

import java.time.Duration;
import java.time.ZoneId;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PaymentConstant {

    public static final String SUCCESS_CODE = "00";
    /** The bank took the money, but the transaction did not succeed at VNPay. */
    public static final String REVERSED_CODE = "04";
    /** The money was taken, but VNPay suspects a fraud. */
    public static final String SUSPECTED_FRAUD_CODE = "07";

    public static final String NOT_FINISHED_CODE = "01";
    public static final String FAILED_CODE = "02";
    /** VNPay knows no such transaction, for example because the student never opened the link. */
    public static final String NOT_FOUND_CODE = "91";

    public static final long AMOUNT_MULTIPLIER = 100L;
    public static final Duration TIME_TO_PAY = Duration.ofMinutes(15);
    public static final Duration TIME_BETWEEN_CHECKS = Duration.ofMinutes(10);
    public static final int MAX_CHECKS = 7;
    /** A transfer that takes longer needs an admin. */
    public static final Duration TIME_TO_PROCESS = Duration.ofMinutes(15);

    /** VNPay and SePay use Vietnam time without saying so. */
    public static final ZoneId PROVIDER_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static final String HMAC_ALGORITHM = "HmacSHA512";

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class VNPayParam {
        public static final String PREFIX = "vnp_";
        public static final String AMOUNT = "vnp_Amount";
        public static final String BANK_CODE = "vnp_BankCode";
        public static final String BANK_TRAN_NO = "vnp_BankTranNo";
        public static final String CARD_TYPE = "vnp_CardType";
        public static final String COMMAND = "vnp_Command";
        public static final String CREATE_DATE = "vnp_CreateDate";
        public static final String IP_ADDRESS = "vnp_IpAddr";
        public static final String ORDER_INFO = "vnp_OrderInfo";
        public static final String PAY_DATE = "vnp_PayDate";
        public static final String RESPONSE_CODE = "vnp_ResponseCode";
        public static final String SECURE_HASH = "vnp_SecureHash";
        public static final String SECURE_HASH_TYPE = "vnp_SecureHashType";
        public static final String TMN_CODE = "vnp_TmnCode";
        public static final String TRANSACTION_STATUS = "vnp_TransactionStatus";
        public static final String TRANSACTION_NO = "vnp_TransactionNo";
        public static final String TXN_REF = "vnp_TxnRef";
        public static final String VERSION = "vnp_Version";
    }
}
