package com.backend.elearning.order.internal;

import com.backend.elearning.order.api.OrderCourseStatisticDto;
import com.backend.elearning.order.api.OrderStatisticDto;
import com.backend.elearning.order.model.OrderDetail;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OrderDetailRepository extends JpaRepository<OrderDetail, Long> {

    boolean existsByCourseId(Long courseId);

    @Query("""
        select count(1)
        from OrderDetail  od
        join od.course c
        join c.user
        where c.user.email = :email
    """)
    long countByInstructor(@Param("email") String email);

    @Query("""
            select c.id
            from OrderDetail od
            join od.course c
            WHERE c.status = 'PUBLISHED'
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

    @Query("""
        SELECT new com.backend.elearning.order.api.OrderStatisticDto(
                      EXTRACT(MONTH FROM o.createdAt),
                      SUM(od.finalPrice)
                  )
        FROM OrderDetail od
        join od.order o
        join od.course c
        join c.user u
        WHERE
            (EXTRACT(YEAR FROM o.createdAt) = :year)
            AND u.email = :email
            and o.status = 'SUCCESS'
        GROUP BY EXTRACT(MONTH FROM o.createdAt)
    """)
    List<OrderStatisticDto> findByYearAndEmail(@Param("year") int year, @Param("email") String email);

    @Query("""
        SELECT new com.backend.elearning.order.api.OrderStatisticDto(
                      EXTRACT(DAY FROM o.createdAt),
                      SUM(od.finalPrice)
                  )
        FROM OrderDetail od
        join od.order o
        join od.course c
        join c.user u
        WHERE EXTRACT(MONTH FROM o.createdAt) = :month
            AND EXTRACT(YEAR FROM o.createdAt) = :year
            AND u.email = :email
            and o.status = 'SUCCESS'
        GROUP BY EXTRACT(DAY FROM o.createdAt)
    """)
    List<OrderStatisticDto> findByMonthAndYearAndEmail(
            @Param("month") int month, @Param("year") int year, @Param("email") String email);

    @Query("""
        select new com.backend.elearning.order.api.OrderCourseStatisticDto(od.course.title, count(*), sum(od.finalPrice))
        from OrderDetail od
        join od.order o
        join od.course c
        join c.user s
        where (:email is null or s.email = :email)
            and o.createdAt between :from and :to
            and o.status = 'SUCCESS'
        group by c.title
    """)
    List<OrderCourseStatisticDto> getStatisticByTime(
            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to, @Param("email") String email);

    @Query("""
        select c
        from OrderDetail c
        join c.course co
        where co.id = :courseId
    """)
    List<OrderDetail> findByCourseId(@Param("courseId") Long courseId);
}
