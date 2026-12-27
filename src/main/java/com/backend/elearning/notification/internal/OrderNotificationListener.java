package com.backend.elearning.notification.internal;

import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.notification.model.NotificationData;
import com.backend.elearning.notification.model.NotificationType;
import com.backend.elearning.order.api.OrderCompletedEvent;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

/** Never sends emails here, because this event is handled again after a failure. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class OrderNotificationListener {

    CourseService courseService;
    StudentService studentService;
    NotificationRecorder notificationRecorder;

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(OrderCompletedEvent event) {
        // The student already owned every course of the order.
        if (event.courseIds().isEmpty()) {
            return;
        }
        Map<Long, CourseListGetVM> courses = courseService.getCourseListGetVMsByIds(event.courseIds());
        List<NotificationData.PurchasedCourse> purchased = event.courseIds().stream()
                .map(courses::get)
                .map(course -> new NotificationData.PurchasedCourse(course.id(), course.title(), course.slug()))
                .toList();
        notificationRecorder.record(
                NotificationType.PURCHASE_COMPLETED,
                NotificationEventKey.order(event.orderId()),
                new NotificationData.Purchase(event.orderId(), purchased),
                studentService.findEntityById(event.studentId()).stream().toList());
    }
}
