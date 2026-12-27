package com.backend.elearning.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "payment")
@AllArgsConstructor
@NoArgsConstructor
@Setter
@Getter
@Builder
public class Payment {
    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    private long amount;
    private String bankCode;
    private String bankTranNo;
    private String cardType;
    private LocalDateTime payDate;

    @Column(name = "order_id")
    private UUID orderId;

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

    /** When the first payment link was created. VNPay needs it to find the transaction. Null without a link. */
    private LocalDateTime linkCreatedAt;

    /** When the outcome arrived, or when the system stopped asking VNPay for it. Null before that. */
    private LocalDateTime resultAt;

    private LocalDateTime lastCheckAt;

    /** How often VNPay was asked for the outcome. */
    private int checkCount;

    /** Kept after the review, to tell that there was one. */
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private EReviewReason reviewReason;

    private LocalDateTime reviewedAt;

    /** The id of the admin who decided. */
    private Long reviewedBy;

    public boolean isUnderReview() {
        return reviewReason != null && reviewedAt == null && status != EPaymentStatus.COMPLETED;
    }
}
