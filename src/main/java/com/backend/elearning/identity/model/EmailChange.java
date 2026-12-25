package com.backend.elearning.identity.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The one email change a student is waiting to confirm. */
@Entity
@NoArgsConstructor
@Getter
@Setter
@Table(name = "email_change")
public class EmailChange extends AbstractAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, unique = true)
    private Student student;

    @Column(nullable = false, length = 50)
    private String newEmail;

    @Column(nullable = false)
    private String currentEmailCode;

    @Column(nullable = false)
    private String newEmailCode;

    @Column(nullable = false)
    private LocalDateTime expiresAt;
}
