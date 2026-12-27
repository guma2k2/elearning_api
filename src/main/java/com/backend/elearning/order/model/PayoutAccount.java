package com.backend.elearning.order.model;

import com.backend.elearning.identity.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** The bank account of an instructor. Rows are written only by the repository, in one statement. */
@Entity
@Table(name = "payout_account")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PayoutAccount {

    @Id
    private Long instructorId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instructor_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User instructor;

    @Column(length = 100, nullable = false)
    private String bankName;

    @Column(length = 30, nullable = false)
    private String accountNumber;

    @Column(length = 100, nullable = false)
    private String accountName;

    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
