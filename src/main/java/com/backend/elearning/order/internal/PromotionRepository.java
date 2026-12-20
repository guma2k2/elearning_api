package com.backend.elearning.order.internal;
import com.backend.elearning.order.model.Promotion;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    @Query("SELECT p FROM Promotion p JOIN p.courses c WHERE c.id = :courseId")
    List<Promotion> findByCourseId(@Param("courseId") Long courseId);
}
