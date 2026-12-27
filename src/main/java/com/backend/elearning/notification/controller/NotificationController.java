package com.backend.elearning.notification.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.notification.model.NotificationVM;
import com.backend.elearning.notification.model.UnreadCountVM;
import com.backend.elearning.notification.service.NotificationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NotificationController {

    NotificationService notificationService;

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<NotificationVM>>> getNotifications(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize,
            @RequestParam(value = "unread", defaultValue = "false") boolean unread) {
        return ResponseEntity.ok(ApiResponse.success(notificationService.getNotifications(pageNum, pageSize, unread)));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<UnreadCountVM>> countUnread() {
        return ResponseEntity.ok(ApiResponse.success(notificationService.countUnread()));
    }

    @PutMapping("/{id}/read")
    public ResponseEntity<ApiResponse<Void>> markRead(@PathVariable("id") Long id) {
        notificationService.markRead(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PutMapping("/read")
    public ResponseEntity<ApiResponse<Void>> markAllRead() {
        notificationService.markAllRead();
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
