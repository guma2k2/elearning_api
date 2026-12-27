package com.backend.elearning.order.internal;

import com.backend.elearning.order.model.CourseAssignPromotion;
import com.backend.elearning.order.model.Promotion;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    /**
     * Held until the transaction ends, so that two changes at once cannot put a course in two overlapping promotions. A
     * row lock is not enough, because the changes can be on two different promotions.
     */
    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('promotion.courses'))", nativeQuery = true)
    Integer lockCoursesAndDates();

    boolean existsByCoursesId(Long courseId);

    @Query("""
        select count(p) > 0
        from Promotion p
        join p.courses c
        where c.id = :courseId and p.startTime < :end and p.endTime > :start
    """)
    boolean existsOverlap(
            @Param("courseId") Long courseId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** Checks all courses of the promotion for the case that it moves to these dates. */
    @Query("""
        select count(other) > 0
        from Promotion p
        join p.courses c
        join Promotion other on other.id <> p.id and c member of other.courses
        where p.id = :id and other.startTime < :end and other.endTime > :start
    """)
    boolean existsOverlapOfAnyCourse(
            @Param("id") Long id, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** Old data can have a course in two running promotions. The higher percentage applies. */
    @Query("""
        select new com.backend.elearning.order.internal.CourseDiscount(c.id, max(p.discountPercent))
        from Promotion p
        join p.courses c
        where c.id in :courseIds and p.startTime <= :now and p.endTime > :now
        group by c.id
    """)
    List<CourseDiscount> findDiscounts(@Param("courseIds") Collection<Long> courseIds, @Param("now") LocalDateTime now);

    /** The courses of this promotion, and those that no overlapping promotion has. */
    @Query("""
        select new com.backend.elearning.order.model.CourseAssignPromotion(
            c.id, c.title, case when c member of p.courses then true else false end)
        from Course c, Promotion p
        where p.id = :id
          and (c member of p.courses
            or not exists (
                select 1
                from Promotion other
                where c member of other.courses
                  and other.startTime < p.endTime and other.endTime > p.startTime))
        order by c.id
    """)
    List<CourseAssignPromotion> findAssignableCourses(@Param("id") Long id);
}
