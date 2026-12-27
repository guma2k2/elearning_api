package com.backend.elearning.order.model;

public record PayoutAccountVM(String bankName, String accountNumber, String accountName) {

    public static PayoutAccountVM fromModel(PayoutAccount account) {
        return new PayoutAccountVM(account.getBankName(), account.getAccountNumber(), account.getAccountName());
    }

    /** The account that the money went to, which can differ from the one of today. */
    public static PayoutAccountVM fromModel(Payout payout) {
        return new PayoutAccountVM(payout.getBankName(), payout.getAccountNumber(), payout.getAccountName());
    }
}
