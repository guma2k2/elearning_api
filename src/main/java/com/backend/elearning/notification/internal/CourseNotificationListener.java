package com.backend.elearning.notification.internal;

import com.backend.elearning.course.api.CourseReviewResult;
import com.backend.elearning.course.api.CourseReviewedEvent;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.notification.model.NotificationData;
import com.backend.elearning.notification.model.NotificationType;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CourseNotificationListener {

    CourseService courseService;
    NotificationRecorder notificationRecorder;

    /** The course may have been deleted since the review. */
    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(CourseReviewedEvent event) {
        courseService.findEntityById(event.courseId()).ifPresent(course -> notifyOwner(event, course));
    }

    private void notifyOwner(CourseReviewedEvent event, Course course) {
        User owner = course.getUser();
        if (owner == null || owner.getId().equals(event.reviewerId())) {
            return;
        }
        // The reason is not part of the event, because it can be too long to be stored there.
        String reason = event.result() == CourseReviewResult.APPROVED ? null : course.getReasonRefused();
        notificationRecorder.record(
                NotificationType.COURSE_REVIEWED,
                NotificationEventKey.courseReview(event.reviewId()),
                new NotificationData.CourseReview(course.getId(), course.getTitle(), event.result(), reason),
                List.of(owner));
    }
}
