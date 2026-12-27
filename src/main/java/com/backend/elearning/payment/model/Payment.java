package com.backend.elearning.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "payment")
@AllArgsConstructor
@NoArgsConstructor
@Setter
@Getter
@Builder
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long amount;
    private String bankCode;
    private String bankTranNo;
    private String cardType;
    private LocalDateTime payDate;

    @Column(name = "order_id")
    private Long orderId;

    @Enumerated(EnumType.STRING)
    private EPaymentStatus status;

    private String studentEmail;

    @Column(unique = true)
    private String txnRef;

    /** The part paid for courses the student already owned. Null when there is nothing to refund. */
    private Long refundAmount;

    private LocalDateTime refundedAt;

    /** Null when nothing had to be paid. */
    private LocalDateTime expiresAt;
}
