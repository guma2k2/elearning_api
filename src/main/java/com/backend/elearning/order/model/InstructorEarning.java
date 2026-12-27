package com.backend.elearning.order.model;

import com.backend.elearning.identity.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** What an instructor gets for one sold course. It keeps the price and the share of the moment of the sale. */
@Entity
@Table(
        name = "instructor_earning",
        uniqueConstraints =
                @UniqueConstraint(name = "uk_instructor_earning_order_detail", columnNames = "order_detail_id"))
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Builder
public class InstructorEarning {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instructor_id")
    private User instructor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_detail_id")
    private OrderDetail orderDetail;

    private long finalPrice;

    private int percent;

    private long amount;

    @Column(nullable = false)
    private LocalDateTime earnedAt;

    /** Null until it is paid. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payout_id")
    private Payout payout;
}
