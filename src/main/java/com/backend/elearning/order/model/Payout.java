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
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One transfer to an instructor, with a copy of the bank account it went to. */
@Entity
@Table(name = "payout")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Builder
public class Payout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instructor_id")
    private User instructor;

    /** The first day of the last month that was paid. Earlier unpaid months are included. */
    @Column(nullable = false)
    private LocalDate month;

    private long amount;

    @Column(length = 100, nullable = false)
    private String reference;

    @Column(length = 100, nullable = false)
    private String bankName;

    @Column(length = 30, nullable = false)
    private String accountNumber;

    @Column(length = 100, nullable = false)
    private String accountName;

    @Column(nullable = false)
    private LocalDateTime paidAt;

    // Without a foreign key, so the admin can still be deleted.
    @Column(nullable = false)
    private Long paidBy;
}
