package com.backend.elearning.payment.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.UtcClock;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.payment.api.BankTransferReceivedEvent;
import com.backend.elearning.payment.model.EPaymentMethod;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.EReviewReason;
import com.backend.elearning.payment.model.ETransactionReason;
import com.backend.elearning.payment.model.ETransactionStatus;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentTransaction;
import com.backend.elearning.payment.model.PaymentTransactionVM;
import com.backend.elearning.payment.model.SePayTransferVM;
import com.backend.elearning.payment.model.TransactionDecisionVM;
import com.backend.elearning.payment.service.PaymentTransactionService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentTransactionServiceImpl implements PaymentTransactionService {

    private static final String INCOMING = "in";

    PaymentRepository paymentRepository;
    PaymentTransactionRepository transactionRepository;
    PaymentOutcome paymentOutcome;
    PaymentCodes paymentCodes;
    SePayConfig sePayConfig;
    UserService userService;
    UtcClock clock;
    ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public void saveTransfer(SePayTransferVM transfer) {
        if (!INCOMING.equals(transfer.transferType())) {
            return;
        }
        if (!sePayConfig.getAccountNumber().equals(transfer.accountNumber())) {
            log.warn("Ignored transfer {} from SePay, because it went to another account", transfer.id());
            return;
        }
        transactionRepository
                .insertIfNew(PaymentTransaction.builder()
                        .provider(EPaymentMethod.SEPAY)
                        .providerTransactionId(transfer.id().toString())
                        .amount(transfer.transferAmount())
                        .content(transfer.content())
                        .referenceCode(transfer.referenceCode())
                        .paidAt(transfer.transactionDate()
                                .atZone(PaymentConstant.PROVIDER_ZONE)
                                .toInstant())
                        .status(ETransactionStatus.RECEIVED)
                        .receivedAt(clock.now())
                        .build())
                .ifPresent(id -> eventPublisher.publishEvent(new BankTransferReceivedEvent(id, transfer.code())));
    }

    @Override
    @Transactional
    public void matchTransfer(Long transactionId, String code) {
        // The payment is locked before the transaction is read, so only its content is read here.
        String content = transactionRepository.findContent(transactionId).orElse(null);
        Set<String> codes = paymentCodes.findIn(code, content);
        List<UUID> paymentIds = paymentRepository.findIdsByPaymentCodes(codes);
        Optional<Payment> payment =
                paymentIds.size() == 1 ? paymentRepository.findByIdForUpdate(paymentIds.getFirst()) : Optional.empty();
        PaymentTransaction transaction = findForUpdate(transactionId);
        // The event can be delivered again, also after an admin handled the transaction.
        if (transaction.getStatus() != ETransactionStatus.RECEIVED) {
            return;
        }
        payment.ifPresentOrElse(
                found -> use(transaction, found),
                () -> paymentOutcome.leaveToAdmin(transaction, ETransactionReason.NO_CODE));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PaymentTransactionVM> getWaitingTransactions(int pageNum, int pageSize) {
        Page<PaymentTransaction> transactions =
                transactionRepository.findWaitingForAdmin(processingLimit(), PageRequest.of(pageNum, pageSize));
        return PageResponse.from(
                transactions, transactions.map(PaymentTransactionVM::fromModel).getContent());
    }

    @Override
    @Transactional
    public void decide(Long transactionId, TransactionDecisionVM request) {
        PaymentTransaction transaction = switch (request.decision()) {
            case ASSIGN -> assign(transactionId, request.orderId());
            case CLOSE -> {
                PaymentTransaction closed = findWaitingForUpdate(transactionId);
                closed.changeStatus(ETransactionStatus.CLOSED);
                yield closed;
            }
        };
        transaction.setHandledBy(
                userService.getByEmail(SecurityUtils.currentUserEmail()).getId());
    }

    private PaymentTransaction assign(Long transactionId, UUID orderId) {
        if (orderId == null) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        List<Payment> payments = paymentRepository.findByOrderIdInOrderById(List.of(orderId));
        PaymentTransaction transaction = findWaitingForUpdate(transactionId);
        if (transaction.getReason() == ETransactionReason.ALREADY_PAID) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        Payment payment = payments.stream()
                .findFirst()
                .orElseThrow(() -> new ApplicationException(ErrorCode.PAYMENT_NOT_FOUND, orderId));
        if (payment.getStatus() == EPaymentStatus.COMPLETED) {
            throw new ApplicationException(ErrorCode.PAYMENT_ALREADY_PROCESSED, orderId);
        }
        use(transaction, payment);
        return transaction;
    }

    /** Both have to be locked. */
    private void use(PaymentTransaction transaction, Payment payment) {
        transaction.setPayment(payment);
        if (payment.getStatus() == EPaymentStatus.COMPLETED) {
            paymentOutcome.leaveToAdmin(transaction, ETransactionReason.ALREADY_PAID);
        } else if (transaction.getAmount() == payment.getAmount()) {
            transaction.changeStatus(ETransactionStatus.APPLIED);
            payment.setBankTranNo(transaction.getReferenceCode());
            paymentOutcome.complete(payment, EPaymentMethod.SEPAY, transaction.getPaidAt());
        } else {
            transaction.changeStatus(ETransactionStatus.MISMATCHED);
            if (!payment.isUnderReview()) {
                payment.setBankTranNo(transaction.getReferenceCode());
            }
            paymentOutcome.startReview(payment, EReviewReason.AMOUNT_MISMATCH);
        }
    }

    private PaymentTransaction findWaitingForUpdate(Long transactionId) {
        PaymentTransaction transaction = findForUpdate(transactionId);
        boolean waiting = transaction.getStatus() == ETransactionStatus.UNMATCHED
                || (transaction.getStatus() == ETransactionStatus.RECEIVED
                        && transaction.getReceivedAt().isBefore(processingLimit()));
        if (!waiting) {
            throw new ApplicationException(ErrorCode.TRANSACTION_NOT_FOUND, transactionId);
        }
        return transaction;
    }

    private PaymentTransaction findForUpdate(Long transactionId) {
        return transactionRepository
                .findByIdForUpdate(transactionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.TRANSACTION_NOT_FOUND, transactionId));
    }

    private Instant processingLimit() {
        return clock.now().minus(PaymentConstant.TIME_TO_PROCESS);
    }
}
