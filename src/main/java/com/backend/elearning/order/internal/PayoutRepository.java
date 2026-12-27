package com.backend.elearning.order.internal;

import com.backend.elearning.order.model.Payout;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayoutRepository extends JpaRepository<Payout, Long> {

    @EntityGraph(attributePaths = "instructor")
    Page<Payout> findAllByOrderByPaidAtDescIdDesc(Pageable pageable);

    Page<Payout> findByInstructorIdOrderByPaidAtDescIdDesc(Long instructorId, Pageable pageable);
}
