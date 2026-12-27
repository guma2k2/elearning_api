package com.backend.elearning.payment.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.payment.model.PaymentTransactionVM;
import com.backend.elearning.payment.model.SePayTransferVM;
import com.backend.elearning.payment.model.TransactionDecisionVM;

/** Money that arrived in the bank account, and money that was paid twice. */
public interface PaymentTransactionService {

    /** Its order is found and completed afterwards. A transfer that was saved before is ignored. */
    void saveTransfer(SePayTransferVM transfer);

    /** Uses a saved transfer for the order of its payment code, or leaves it to the admins. */
    void matchTransfer(Long transactionId, String code);

    PageResponse<PaymentTransactionVM> getWaitingTransactions(int pageNum, int pageSize);

    void decide(Long transactionId, TransactionDecisionVM request);
}
