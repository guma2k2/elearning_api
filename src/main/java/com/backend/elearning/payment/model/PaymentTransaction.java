package com.backend.elearning.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import lombok.Setter;

/** Money that arrived once: every transfer through SePay, and VNPay payments for an order that was already paid. */
@Entity
@Table(
        name = "payment_transaction",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_payment_transaction_provider_id",
                        columnNames = {"provider", "provider_transaction_id"}))
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class PaymentTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private EPaymentMethod provider;

    @Column(length = 50, nullable = false)
    private String providerTransactionId;

    /** Null when it is not known which payment the money is for. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id")
    private Payment payment;

    private long amount;

    @Column(columnDefinition = "text")
    private String content;

    private String referenceCode;

    @Column(nullable = false)
    private LocalDateTime paidAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private ETransactionStatus status;

    /** Null unless the status is UNMATCHED. */
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private ETransactionReason reason;

    @Column(nullable = false)
    private LocalDateTime receivedAt;

    /** The id of the admin who assigned or closed it. */
    private Long handledBy;

    public void changeStatus(ETransactionStatus status) {
        this.status = status;
        this.reason = null;
    }

    public void leaveToAdmin(ETransactionReason reason) {
        this.status = ETransactionStatus.UNMATCHED;
        this.reason = reason;
    }
}
