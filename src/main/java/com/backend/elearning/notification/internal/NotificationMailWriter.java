package com.backend.elearning.notification.internal;

import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.notification.internal.NotificationMail.Line;
import com.backend.elearning.notification.model.NotificationData;
import com.backend.elearning.notification.model.NotificationType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** Writes the emails about notifications, in English. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NotificationMailWriter {

    private static final String LINE_BREAKS = "\\R+";

    NotificationLinks links;

    public NotificationMail write(NotificationType type, NotificationData data, AccountType recipientType) {
        return switch (data) {
            case NotificationData.Purchase purchase -> aboutPurchase(purchase);
            case NotificationData.Post post -> aboutPost(type, post, recipientType);
            case NotificationData.CourseReview review -> aboutReview(review);
            case NotificationData.PaymentAction action -> aboutPayment(action);
        };
    }

    private NotificationMail aboutPurchase(NotificationData.Purchase purchase) {
        List<Line> lines = new ArrayList<>();
        purchase.courses().forEach(course -> add(lines, MailConstant.Label.COURSE, course.title()));
        add(lines, MailConstant.Label.ORDER, purchase.orderId());
        return new NotificationMail(MailConstant.Subject.PURCHASE_COMPLETED, lines, links.myCourses());
    }

    private NotificationMail aboutPost(NotificationType type, NotificationData.Post post, AccountType recipientType) {
        String subject = type == NotificationType.NEW_QUESTION
                ? MailConstant.Subject.NEW_QUESTION
                : MailConstant.Subject.NEW_ANSWER;
        List<Line> lines = new ArrayList<>();
        add(lines, MailConstant.Label.COURSE, post.courseTitle());
        add(lines, MailConstant.Label.LECTURE, post.lectureTitle());
        add(lines, MailConstant.Label.QUESTION, post.questionTitle());
        add(lines, MailConstant.Label.WRITTEN_BY, post.actorName());
        add(lines, MailConstant.Label.MESSAGE, post.excerpt());
        return new NotificationMail(subjectWith(subject, post.courseTitle()), lines, linkTo(post, recipientType));
    }

    private String linkTo(NotificationData.Post post, AccountType recipientType) {
        String link = switch (recipientType) {
            case STUDENT ->
                NotificationLinks.fill(
                        links.studentQuestion(), MailConstant.Placeholder.COURSE_SLUG, post.courseSlug());
            case STAFF ->
                NotificationLinks.fill(links.instructorQuestion(), MailConstant.Placeholder.COURSE_ID, post.courseId());
        };
        link = NotificationLinks.fill(link, MailConstant.Placeholder.LECTURE_ID, post.lectureId());
        return NotificationLinks.fill(link, MailConstant.Placeholder.QUESTION_ID, post.questionId());
    }

    private NotificationMail aboutReview(NotificationData.CourseReview review) {
        String subject = switch (review.result()) {
            case APPROVED -> MailConstant.Subject.COURSE_APPROVED;
            case REFUSED -> MailConstant.Subject.COURSE_REFUSED;
            case TAKEN_DOWN -> MailConstant.Subject.COURSE_TAKEN_DOWN;
        };
        List<Line> lines = new ArrayList<>();
        add(lines, MailConstant.Label.COURSE, review.courseTitle());
        add(lines, MailConstant.Label.REASON, review.reason());
        String link =
                NotificationLinks.fill(links.instructorCourse(), MailConstant.Placeholder.COURSE_ID, review.courseId());
        return new NotificationMail(subjectWith(subject, review.courseTitle()), lines, link);
    }

    private NotificationMail aboutPayment(NotificationData.PaymentAction action) {
        String subject = switch (action.kind()) {
            case REFUND -> MailConstant.Subject.REFUND;
            case REVIEW -> MailConstant.Subject.PAYMENT_REVIEW;
            case TRANSACTION -> MailConstant.Subject.TRANSACTION;
        };
        List<Line> lines = new ArrayList<>();
        add(lines, MailConstant.Label.AMOUNT, String.format(Locale.ENGLISH, "%,d VND", action.amount()));
        add(lines, MailConstant.Label.ORDER, action.orderId());
        add(lines, MailConstant.Label.PAYMENT, action.paymentId());
        add(lines, MailConstant.Label.TRANSACTION, action.transactionId());
        String link = NotificationLinks.fill(links.adminPayments(), MailConstant.Placeholder.KIND, action.kind());
        return new NotificationMail(subject, lines, link);
    }

    private static void add(List<Line> lines, String label, @Nullable Object value) {
        if (value != null) {
            lines.add(new Line(label, value.toString()));
        }
    }

    /** A line break would end the subject and start another header. */
    private static String subjectWith(String subject, String courseTitle) {
        return subject.formatted(courseTitle.replaceAll(LINE_BREAKS, " "));
    }
}
