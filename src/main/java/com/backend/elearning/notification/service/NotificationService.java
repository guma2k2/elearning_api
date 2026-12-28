package com.backend.elearning.notification.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.UtcClock;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.MfaAccount;
import com.backend.elearning.notification.internal.NotificationMapper;
import com.backend.elearning.notification.internal.NotificationRepository;
import com.backend.elearning.notification.model.Notification;
import com.backend.elearning.notification.model.NotificationVM;
import com.backend.elearning.notification.model.UnreadCountVM;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The bell of the account that is logged in. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NotificationService {

    NotificationRepository notificationRepository;
    NotificationMapper notificationMapper;

    @Transactional(readOnly = true)
    public PageResponse<NotificationVM> getNotifications(int pageNum, int pageSize, boolean unread) {
        Page<Notification> notifications =
                notificationRepository.findInBell(currentAccount(), unread, PageRequest.of(pageNum, pageSize));
        return PageResponse.from(
                notifications, notifications.map(notificationMapper::toVM).getContent());
    }

    @Transactional(readOnly = true)
    public UnreadCountVM countUnread() {
        return new UnreadCountVM(notificationRepository.countUnread(currentAccount()));
    }

    /** Keeps the time when it was read first. */
    @Transactional
    public void markRead(Long id) {
        if (!notificationRepository.existsInBell(currentAccount(), id)) {
            throw new ApplicationException(ErrorCode.NOTIFICATION_NOT_FOUND, id);
        }
        notificationRepository.markRead(id, UtcClock.read());
    }

    @Transactional
    public void markAllRead() {
        notificationRepository.markAllRead(currentAccount(), UtcClock.read());
    }

    /** Not the email, because a student and a staff user can have the same one. */
    private static AccountRef currentAccount() {
        return ((MfaAccount) SecurityUtils.currentAccount()).ref();
    }
}
