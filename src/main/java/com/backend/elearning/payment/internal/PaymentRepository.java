package com.backend.elearning.payment.internal;

import com.backend.elearning.payment.api.PaymentStatisticDto;
import com.backend.elearning.payment.model.Payment;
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
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findByOrderIdAndStudentId(UUID orderId, Long studentId);

    @Query("select p.orderId from Payment p where p.status = 'PENDING' and p.expiresAt <= :now order by p.id")
    List<UUID> findExpiredOrderIds(@Param("now") LocalDateTime now);

    /** Payments that a student may have paid on VNPay's page, whatever happened to their order. */
    @Query("""
        select p
        from Payment p
        where p.linkCreatedAt is not null and p.resultAt is null and p.expiresAt <= :now
            and (p.lastCheckAt is null or p.lastCheckAt <= :lastCheckUntil)
        order by p.expiresAt, p.id
    """)
    List<Payment> findWithoutResult(
            @Param("now") LocalDateTime now, @Param("lastCheckUntil") LocalDateTime lastCheckUntil);

    // Locked because VNPay's IPN and the student's callback can confirm the same payment at once.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findByTxnRef(String txnRef);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Payment> findByOrderIdInOrderById(Collection<UUID> orderIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") UUID id);

    /** The same condition as in {@link Payment#isUnderReview()}. */
    @Query("""
        select p
        from Payment p
        where p.reviewReason is not null and p.reviewedAt is null and p.status <> 'COMPLETED'
        order by coalesce(
            p.resultAt,
            (select min(t.receivedAt) from PaymentTransaction t where t.payment = p and t.status = 'MISMATCHED')), p.id
    """)
    Page<Payment> findUnderReview(Pageable pageable);

    List<Payment> findByOrderId(UUID orderId);

    @Query("select p.id from Payment p where p.paymentCode in :codes")
    List<UUID> findIdsByPaymentCodes(@Param("codes") Collection<String> codes);

    Page<Payment> findByRefundAmountNotNullAndRefundedAtNullOrderByPayDateAscIdAsc(Pageable pageable);

    @Query("""
        SELECT new com.backend.elearning.payment.api.PaymentStatisticDto(
                      EXTRACT(MONTH FROM p.payDate),
                      SUM(p.amount)
                  )
        FROM Payment p
        WHERE
            (EXTRACT(YEAR FROM p.payDate) = :year)
        GROUP BY EXTRACT(MONTH FROM p.payDate)
    """)
    List<PaymentStatisticDto> findByYear(@Param("year") int year);

    @Query("""
        SELECT new com.backend.elearning.payment.api.PaymentStatisticDto(
                      EXTRACT(DAY FROM p.payDate),
                      SUM(p.amount)
                  )
        FROM Payment p
        WHERE EXTRACT(MONTH FROM p.payDate) = :month
            AND EXTRACT(YEAR FROM p.payDate) = :year
        GROUP BY EXTRACT(DAY FROM p.payDate)
    """)
    List<PaymentStatisticDto> findByMonthAndYear(@Param("month") int month, @Param("year") int year);
}
