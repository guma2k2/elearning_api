package com.backend.elearning.payment.internal;

import com.backend.elearning.payment.api.BankTransferReceivedEvent;
import com.backend.elearning.payment.service.PaymentTransactionService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BankTransferReceivedEventListener {

    PaymentTransactionService transactionService;

    @ApplicationModuleListener
    public void on(BankTransferReceivedEvent event) {
        transactionService.matchTransfer(event.transactionId(), event.code());
    }
}
