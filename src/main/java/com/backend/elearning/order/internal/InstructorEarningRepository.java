package com.backend.elearning.order.internal;

import com.backend.elearning.order.model.EarningVM;
import com.backend.elearning.order.model.InstructorEarning;
import com.backend.elearning.order.model.Payout;
import com.backend.elearning.order.model.PayoutBalanceVM;
import com.backend.elearning.order.model.PayoutDueProjection;
import jakarta.persistence.LockModeType;
import java.time.Instant;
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

    /** The time zones of the instructors with unpaid earnings, each one once. */
    @Query("""
        select distinct coalesce(u.timezone, 'UTC')
        from InstructorEarning e
        join e.instructor u
        where e.payout is null
    """)
    List<String> findTimeZonesOfUnpaid();

    /**
     * The month ends in the time zone of each instructor. PostgreSQL does not know every time zone of Java, such as
     * Asia/Saigon, so the end of the month comes for each time zone, in the same order.
     */
    @Query(nativeQuery = true, value = """
        select u.id as instructor_id, u.first_name, u.last_name, u.email,
            cast(sum(e.amount) as bigint) as amount, count(e.id) as earning_count,
            a.bank_name, a.account_number, a.account_name
        from instructor_earning e
        join "user" u on u.id = e.instructor_id
        join unnest(cast(:timezones as text[]), cast(:monthEnds as timestamptz[])) as zone(name, month_end)
            on zone.name = coalesce(u.timezone, 'UTC')
        left join payout_account a on a.instructor_id = u.id
        where e.payout_id is null and e.earned_at < zone.month_end
        group by u.id, a.instructor_id
        order by u.id
    """, countQuery = """
        select count(distinct u.id)
        from instructor_earning e
        join "user" u on u.id = e.instructor_id
        join unnest(cast(:timezones as text[]), cast(:monthEnds as timestamptz[])) as zone(name, month_end)
            on zone.name = coalesce(u.timezone, 'UTC')
        where e.payout_id is null and e.earned_at < zone.month_end
    """)
    Page<PayoutDueProjection> findDue(
            @Param("timezones") String[] timezones, @Param("monthEnds") Instant[] monthEnds, Pageable pageable);

    // Ordered, so two payouts at once lock the rows in the same order.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select e
        from InstructorEarning e
        where e.instructor.id = :instructorId and e.payout is null and e.earnedAt < :before
        order by e.id
    """)
    List<InstructorEarning> findUnpaidForUpdate(
            @Param("instructorId") Long instructorId, @Param("before") Instant before);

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
    PayoutBalanceVM findBalance(@Param("instructorId") Long instructorId, @Param("currentMonth") Instant currentMonth);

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
