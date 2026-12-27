package com.backend.elearning.notification.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

/** One event for one account. Rows are only inserted by {@code NotificationRepository.insertIfNew}. */
@Entity
@Table(
        name = "notification",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uk_notification_student_event",
                    columnNames = {"student_id", "event_key"}),
            @UniqueConstraint(
                    name = "uk_notification_user_event",
                    columnNames = {"user_id", "event_key"})
        },
        indexes = {
            @Index(name = "idx_notification_student", columnList = "student_id, id"),
            @Index(name = "idx_notification_user", columnList = "user_id, id")
        })
@Check(name = "notification_has_one_account", constraints = "(student_id is null) <> (user_id is null)")
@Getter
@NoArgsConstructor
public class Notification extends AbstractAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Exactly one of the student and the user is the recipient. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(length = 50, nullable = false)
    private NotificationType type;

    /** Names the event, so that handling it again does not create a second row. */
    @Column(length = 100, nullable = false)
    private String eventKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String data;

    /** False when it was only sent by email. */
    @Column(nullable = false)
    private boolean inApp;

    /** Null means unread. */
    private LocalDateTime readAt;

    public MfaAccount recipient() {
        return student != null ? student : user;
    }
}
