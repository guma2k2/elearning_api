package com.backend.elearning.notification.internal;

import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.notification.model.Notification;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** What the account sees in the bell. */
    String IN_BELL = """
         n.inApp = true
         and ((:#{#account.type().name()} = 'STUDENT' and n.student.id = :#{#account.id()})
              or (:#{#account.type().name()} = 'STAFF' and n.user.id = :#{#account.id()}))
        """;

    /** Returns the new id, or nothing when the account was already notified about the event. */
    @Query(nativeQuery = true, value = """
        insert into notification (student_id, user_id, type, event_key, data, in_app, created_at, updated_at)
        values
            (case when :#{#account.type().name()} = 'STUDENT' then cast(:#{#account.id()} as bigint) end,
             case when :#{#account.type().name()} = 'STAFF' then cast(:#{#account.id()} as bigint) end,
             :type, :eventKey, cast(:data as jsonb), :inApp, :createdAt, :createdAt)
        on conflict do nothing
        returning id
    """)
    Optional<Long> insertIfNew(
            @Param("account") AccountRef account,
            @Param("type") String type,
            @Param("eventKey") String eventKey,
            @Param("data") String data,
            @Param("inApp") boolean inApp,
            @Param("createdAt") LocalDateTime createdAt);

    /** Has its own transaction, so that no connection is kept while an email is sent. */
    @Transactional(readOnly = true)
    @Query("""
        select n
        from Notification n
        left join fetch n.student
        left join fetch n.user
        where n.id = :id
    """)
    Optional<Notification> findWithRecipient(@Param("id") Long id);

    @Query("select n from Notification n where (:unread = false or n.readAt is null) and " + IN_BELL
            + " order by n.id desc")
    Page<Notification> findInBell(
            @Param("account") AccountRef account, @Param("unread") boolean unread, Pageable pageable);

    @Query("select count(n) from Notification n where n.readAt is null and " + IN_BELL)
    long countUnread(@Param("account") AccountRef account);

    @Query("select count(n) > 0 from Notification n where n.id = :id and " + IN_BELL)
    boolean existsInBell(@Param("account") AccountRef account, @Param("id") Long id);

    @Modifying
    @Query("update Notification n set n.readAt = :readAt where n.id = :id and n.readAt is null")
    void markRead(@Param("id") Long id, @Param("readAt") LocalDateTime readAt);

    @Modifying
    @Query("update Notification n set n.readAt = :readAt where n.readAt is null and " + IN_BELL)
    void markAllRead(@Param("account") AccountRef account, @Param("readAt") LocalDateTime readAt);
}
