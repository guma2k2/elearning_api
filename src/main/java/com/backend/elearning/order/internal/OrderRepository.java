package com.backend.elearning.order.internal;

import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderStatusVM;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OrderRepository extends JpaRepository<Order, UUID> {

    boolean existsByCouponId(Long couponId);

    /** Coupons without any use are left out. */
    @Query("""
        select new com.backend.elearning.order.internal.CouponUseCount(o.coupon.id, count(o))
        from Order o
        where o.coupon.id in :couponIds and o.status in ('SUCCESS', 'PENDING')
        group by o.coupon.id
    """)
    List<CouponUseCount> countCouponUses(@Param("couponIds") Collection<Long> couponIds);

    /** The orders of one student can be left out. */
    @Query("""
        select count(o)
        from Order o
        where o.coupon.id = :couponId and o.status in ('SUCCESS', 'PENDING')
          and (:exceptStudentId is null or o.student.id <> :exceptStudentId)
    """)
    long countCouponUses(@Param("couponId") Long couponId, @Param("exceptStudentId") Long exceptStudentId);

    List<Order> findByStudentIdAndCouponId(Long studentId, Long couponId);

    @Query("select o.student.id from Order o where o.id = :orderId")
    Optional<Long> findStudentId(@Param("orderId") UUID orderId);

    @Query("""
        select new com.backend.elearning.order.model.OrderStatusVM(o.status, o.failureCode)
        from Order o
        where o.id = :orderId and o.student.email = :email
    """)
    Optional<OrderStatusVM> findStatus(@Param("orderId") UUID orderId, @Param("email") String email);

    @Query("""
        update Order o
        set o.status =:status
        where o.id = :orderId
    """)
    @Modifying
    void updateOrderStatus(@Param("orderId") UUID orderId, @Param("status") EOrderStatus status);

    @Query("""
            select o
            from Order o
            left join fetch o.student s
            left join fetch o.coupon c
            left join fetch o.orderDetails
            where s.email =:email
            order by o.createdAt desc
        """)
    List<Order> findAllByStudent(@Param("email") String email);

    @Query("""
            select o
            from Order o
            left join fetch o.student s
            left join fetch o.coupon c
            left join fetch o.orderDetails
            where s.email =:email and o.status = :status
        """)
    List<Order> findAllByStudentAndStatus(@Param("email") String email, @Param("status") EOrderStatus status);

    @Query("""
            select o
            from Order o
            left join fetch o.student s
            left join fetch o.coupon c
            left join fetch o.orderDetails
            where o.id = :id
        """)
    Optional<Order> findByIdCustom(@Param("id") UUID orderId);

    // The casts tell PostgreSQL the type of a limit that is null.
    @Query("""
            select o
            from Order o
            left join fetch o.student s
            left join fetch o.coupon
            left join fetch o.orderDetails
            where o.id = :orderId
            and (cast(:start as Instant) is null or o.createdAt >= :start)
            and (cast(:end as Instant) is null or o.createdAt < :end)
        """)
    Page<Order> findAllCustomWithId(
            Pageable pageable,
            @Param("orderId") UUID orderId,
            @Param("start") @Nullable Instant start,
            @Param("end") @Nullable Instant end);

    @Query("""
            select o
            from Order o
            left join fetch o.student s
            left join fetch o.coupon
            left join fetch o.orderDetails
            where o.status = :status
            and (cast(:start as Instant) is null or o.createdAt >= :start)
            and (cast(:end as Instant) is null or o.createdAt < :end)
        """)
    Page<Order> findAllCustomWithStatus(
            Pageable pageable,
            @Param("status") EOrderStatus status,
            @Param("start") @Nullable Instant start,
            @Param("end") @Nullable Instant end);

    @Query("""
            select o
            from Order o
            left join fetch o.student s
            left join fetch o.coupon
            left join fetch o.orderDetails
            where o.status = :status and o.id = :orderId
            and (cast(:start as Instant) is null or o.createdAt >= :start)
            and (cast(:end as Instant) is null or o.createdAt < :end)
        """)
    Page<Order> findAllCustomWithStatusAndId(
            Pageable pageable,
            @Param("status") EOrderStatus status,
            @Param("orderId") UUID orderId,
            @Param("start") @Nullable Instant start,
            @Param("end") @Nullable Instant end);

    @Query("""
            select o
            from Order o
            left join fetch o.student s
            left join fetch o.coupon
            left join fetch o.orderDetails
            where (cast(:start as Instant) is null or o.createdAt >= :start)
            and (cast(:end as Instant) is null or o.createdAt < :end)
        """)
    Page<Order> findAllCustom(
            Pageable pageable, @Param("start") @Nullable Instant start, @Param("end") @Nullable Instant end);
}
