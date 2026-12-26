package com.backend.elearning.identity.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** One login of a student or a staff user. The token names it, and stops working once it is revoked. */
@Entity
@Table(
        name = "session",
        indexes = {
            @Index(name = "idx_session_student_id", columnList = "student_id"),
            @Index(name = "idx_session_user_id", columnList = "user_id"),
            @Index(name = "idx_session_expires_at", columnList = "expires_at")
        })
@Check(name = "session_has_one_account", constraints = "(student_id is null) <> (user_id is null)")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Builder
public class LoginSession extends AbstractAuditEntity {

    public static final int MAX_USER_AGENT_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(length = MAX_USER_AGENT_LENGTH)
    private String userAgent;

    @Column(nullable = false)
    private String ipAddress;

    @Column(nullable = false)
    private Instant lastSeenAt;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant revokedAt;
}
