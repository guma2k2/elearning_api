package com.backend.elearning.payment.internal;

import com.backend.elearning.payment.model.ETransactionReason;
import com.backend.elearning.payment.model.ETransactionStatus;
import com.backend.elearning.payment.model.PaymentTransaction;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Always lock the payment before its transactions. */
@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    /** Returns the new id, or nothing when the gateway reported this transaction before. */
    @Query(nativeQuery = true, value = """
        insert into payment_transaction
            (provider, provider_transaction_id, payment_id, amount, content, reference_code, paid_at, status, reason,
             received_at)
        values
            (:#{#transaction.provider.name()}, :#{#transaction.providerTransactionId},
             cast(:#{#transaction.payment?.id} as uuid), :#{#transaction.amount},
             cast(:#{#transaction.content} as text), cast(:#{#transaction.referenceCode} as text),
             :#{#transaction.paidAt}, :#{#transaction.status.name()}, cast(:#{#transaction.reason?.name()} as text),
             :#{#transaction.receivedAt})
        on conflict (provider, provider_transaction_id) do nothing
        returning id
    """)
    Optional<Long> insertIfNew(@Param("transaction") PaymentTransaction transaction);

    @Query("select t.content from PaymentTransaction t where t.id = :id")
    Optional<String> findContent(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PaymentTransaction t where t.id = :id")
    Optional<PaymentTransaction> findByIdForUpdate(@Param("id") Long id);

    /** Transactions received before the given time should have been handled by the system, but were not. */
    @Query("""
        select t
        from PaymentTransaction t
        left join fetch t.payment
        where t.status = 'UNMATCHED' or (t.status = 'RECEIVED' and t.receivedAt < :receivedBefore)
        order by t.receivedAt, t.id
    """)
    Page<PaymentTransaction> findWaitingForAdmin(
            @Param("receivedBefore") LocalDateTime receivedBefore, Pageable pageable);

    @Query("""
        select new com.backend.elearning.payment.internal.MismatchedTransfers(
            t.payment.id, sum(t.amount), min(t.receivedAt))
        from PaymentTransaction t
        where t.payment.id in :paymentIds and t.status = 'MISMATCHED'
        group by t.payment.id
    """)
    List<MismatchedTransfers> findMismatched(@Param("paymentIds") Collection<UUID> paymentIds);

    List<PaymentTransaction> findByPaymentIdAndStatus(UUID paymentId, ETransactionStatus status);

    /** Returns how many transactions of the payment had a wrong amount. */
    @Modifying
    @Query("""
        update PaymentTransaction t
        set t.status = :status, t.reason = :reason
        where t.payment.id = :paymentId and t.status = 'MISMATCHED'
    """)
    int settleMismatched(
            @Param("paymentId") UUID paymentId,
            @Param("status") ETransactionStatus status,
            @Param("reason") ETransactionReason reason);
}
