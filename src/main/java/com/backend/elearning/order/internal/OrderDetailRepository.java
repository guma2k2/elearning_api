package com.backend.elearning.order.internal;

import com.backend.elearning.order.api.CourseRevenueDto;
import com.backend.elearning.order.api.DailyRevenueDto;
import com.backend.elearning.order.model.OrderDetail;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OrderDetailRepository extends JpaRepository<OrderDetail, Long> {

    boolean existsByCourseId(Long courseId);

    /** Counts each order once. Without an email, the courses of everyone count. */
    @Query("""
        select count(distinct o.id)
        from OrderDetail od
        join od.order o
        join od.course c
        left join c.user u
        where o.status = 'SUCCESS' and od.alreadyOwned = false
            and (:email is null or u.email = :email)
    """)
    long countOrdersWithSales(@Param("email") @Nullable String email);

    @Query("""
            select c.id
            from OrderDetail od
            join od.order o
            join od.course c
            WHERE c.status = 'PUBLISHED' and o.status = 'SUCCESS' and od.alreadyOwned = false
            GROUP BY c.id
            ORDER BY COUNT(c.id) DESC
        """)
    Page<Long> getBestSellerCourses(Pageable pageable);

    @Query("""
        select od
        from OrderDetail od
        join fetch od.order o
        join fetch  od.course
        where o.id = :orderId
    """)
    List<OrderDetail> findByOrderId(@Param("orderId") UUID orderId);

    @Query("""
        select od
        from OrderDetail od
        join fetch od.order o
        where o.student.id = :studentId and od.course.id in :courseIds
    """)
    List<OrderDetail> findByStudentIdAndCourseIds(
            @Param("studentId") Long studentId, @Param("courseIds") Collection<Long> courseIds);

    /** Days without sales are left out. Without an email, the courses of everyone count. */
    @Query("""
        select new com.backend.elearning.order.api.DailyRevenueDto(
            cast(o.completedAt as LocalDate), sum(od.finalPrice))
        from OrderDetail od
        join od.order o
        join od.course c
        left join c.user u
        where o.status = 'SUCCESS' and od.alreadyOwned = false
            and o.completedAt >= :start and o.completedAt < :end
            and (:email is null or u.email = :email)
        group by cast(o.completedAt as LocalDate)
    """)
    List<DailyRevenueDto> findDailyRevenue(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("email") @Nullable String email);

    /** Highest revenue first. Without an email, the courses of everyone count. */
    @Query("""
        select new com.backend.elearning.order.api.CourseRevenueDto(c.id, c.title, count(od), sum(od.finalPrice))
        from OrderDetail od
        join od.order o
        join od.course c
        left join c.user u
        where o.status = 'SUCCESS' and od.alreadyOwned = false
            and o.completedAt >= :start and o.completedAt < :end
            and (:email is null or u.email = :email)
        group by c.id, c.title
        order by sum(od.finalPrice) desc, c.id
    """)
    List<CourseRevenueDto> findCourseRevenue(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("email") @Nullable String email);

    @Query("""
        select c
        from OrderDetail c
        join c.course co
        where co.id = :courseId
    """)
    List<OrderDetail> findByCourseId(@Param("courseId") Long courseId);
}
