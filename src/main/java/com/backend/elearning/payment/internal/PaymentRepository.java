package com.backend.elearning.payment.internal;
import com.backend.elearning.payment.model.Payment;

import com.backend.elearning.payment.api.PaymentStatisticDto;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByOrderIdAndStudentEmail(Long orderId, String studentEmail);

    // Locked because VNPay's IPN and the student's callback can confirm the same payment at once.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findByTxnRef(String txnRef);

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
    List<PaymentStatisticDto> findByMonthAndYear(@Param("month") int month,
                                                 @Param("year") int year
    );
}
