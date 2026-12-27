package com.backend.elearning.order.internal;

import com.backend.elearning.order.model.EarningVM;
import com.backend.elearning.order.model.InstructorEarning;
import com.backend.elearning.order.model.Payout;
import com.backend.elearning.order.model.PayoutBalanceVM;
import com.backend.elearning.order.model.PayoutDueVM;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InstructorEarningRepository extends JpaRepository<InstructorEarning, Long> {

    @Query(value = """
        select new com.backend.elearning.order.model.PayoutDueVM(
            u.id, u.firstName, u.lastName, u.email, sum(e.amount), count(e),
            a.bankName, a.accountNumber, a.accountName)
        from InstructorEarning e
        join e.instructor u
        left join PayoutAccount a on a.instructorId = u.id
        where e.payout is null and e.earnedAt < :before
        group by u.id, u.firstName, u.lastName, u.email, a.bankName, a.accountNumber, a.accountName
        order by u.id
    """, countQuery = """
        select count(distinct e.instructor.id)
        from InstructorEarning e
        where e.payout is null and e.earnedAt < :before
    """)
    Page<PayoutDueVM> findDue(@Param("before") LocalDateTime before, Pageable pageable);

    // Ordered, so two payouts at once lock the rows in the same order.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select e
        from InstructorEarning e
        where e.instructor.id = :instructorId and e.payout is null and e.earnedAt < :before
        order by e.id
    """)
    List<InstructorEarning> findUnpaidForUpdate(
            @Param("instructorId") Long instructorId, @Param("before") LocalDateTime before);

    // By id, because an earning that was saved after the rows were locked is not part of the amount.
    @Modifying
    @Query("update InstructorEarning e set e.payout = :payout where e.id in :ids")
    void markPaid(@Param("ids") Collection<Long> ids, @Param("payout") Payout payout);

    @Query("""
        select new com.backend.elearning.order.model.PayoutBalanceVM(
            coalesce(sum(e.amount), 0L),
            coalesce(sum(case when e.earnedAt < :currentMonth then e.amount else 0L end), 0L))
        from InstructorEarning e
        where e.instructor.id = :instructorId and e.payout is null
    """)
    PayoutBalanceVM findBalance(
            @Param("instructorId") Long instructorId, @Param("currentMonth") LocalDateTime currentMonth);

    // Not as entities, because every course would load its instructor and category.
    @Query(value = """
        select new com.backend.elearning.order.model.EarningVM(
            c.title, e.finalPrice, e.percent, e.amount, e.earnedAt, e.payout.id)
        from InstructorEarning e
        join e.orderDetail od
        join od.course c
        where e.instructor.id = :instructorId
        order by e.earnedAt desc, e.id desc
    """, countQuery = "select count(e) from InstructorEarning e where e.instructor.id = :instructorId")
    Page<EarningVM> findByInstructorId(@Param("instructorId") Long instructorId, Pageable pageable);
}
