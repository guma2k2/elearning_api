package com.backend.elearning.notification.internal;

import com.backend.elearning.common.language.Translator;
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

/** Writes the emails about notifications in the language of the recipient. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class NotificationMailWriter {

    private static final String LINE_BREAKS = "\\R+";

    NotificationLinks links;
    Translator translator;

    public NotificationMail write(
            NotificationType type, NotificationData data, AccountType recipientType, Locale language) {
        return switch (data) {
            case NotificationData.Purchase purchase -> aboutPurchase(purchase, language);
            case NotificationData.Post post -> aboutPost(type, post, recipientType, language);
            case NotificationData.CourseReview review -> aboutReview(review, language);
            case NotificationData.PaymentAction action -> aboutPayment(action, language);
        };
    }

    private NotificationMail aboutPurchase(NotificationData.Purchase purchase, Locale language) {
        List<Line> lines = new ArrayList<>();
        purchase.courses().forEach(course -> add(lines, language, MailConstant.Label.COURSE, course.title()));
        add(lines, language, MailConstant.Label.ORDER, purchase.orderId());
        return new NotificationMail(
                translator.translate(language, MailConstant.Subject.PURCHASE_COMPLETED), lines, links.myCourses());
    }

    private NotificationMail aboutPost(
            NotificationType type, NotificationData.Post post, AccountType recipientType, Locale language) {
        String subject = type == NotificationType.NEW_QUESTION
                ? MailConstant.Subject.NEW_QUESTION
                : MailConstant.Subject.NEW_ANSWER;
        List<Line> lines = new ArrayList<>();
        add(lines, language, MailConstant.Label.COURSE, post.courseTitle());
        add(lines, language, MailConstant.Label.LECTURE, post.lectureTitle());
        add(lines, language, MailConstant.Label.QUESTION, post.questionTitle());
        add(lines, language, MailConstant.Label.WRITTEN_BY, post.actorName());
        add(lines, language, MailConstant.Label.MESSAGE, post.excerpt());
        return new NotificationMail(
                subjectWith(language, subject, post.courseTitle()), lines, linkTo(post, recipientType));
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

    private NotificationMail aboutReview(NotificationData.CourseReview review, Locale language) {
        String subject = switch (review.result()) {
            case APPROVED -> MailConstant.Subject.COURSE_APPROVED;
            case REFUSED -> MailConstant.Subject.COURSE_REFUSED;
            case TAKEN_DOWN -> MailConstant.Subject.COURSE_TAKEN_DOWN;
        };
        List<Line> lines = new ArrayList<>();
        add(lines, language, MailConstant.Label.COURSE, review.courseTitle());
        add(lines, language, MailConstant.Label.REASON, review.reason());
        String link =
                NotificationLinks.fill(links.instructorCourse(), MailConstant.Placeholder.COURSE_ID, review.courseId());
        return new NotificationMail(subjectWith(language, subject, review.courseTitle()), lines, link);
    }

    private NotificationMail aboutPayment(NotificationData.PaymentAction action, Locale language) {
        String subject = switch (action.kind()) {
            case REFUND -> MailConstant.Subject.REFUND;
            case REVIEW -> MailConstant.Subject.PAYMENT_REVIEW;
            case TRANSACTION -> MailConstant.Subject.TRANSACTION;
        };
        List<Line> lines = new ArrayList<>();
        add(lines, language, MailConstant.Label.AMOUNT, String.format(language, "%,d VND", action.amount()));
        add(lines, language, MailConstant.Label.ORDER, action.orderId());
        add(lines, language, MailConstant.Label.PAYMENT, action.paymentId());
        add(lines, language, MailConstant.Label.TRANSACTION, action.transactionId());
        String link = NotificationLinks.fill(links.adminPayments(), MailConstant.Placeholder.KIND, action.kind());
        return new NotificationMail(translator.translate(language, subject), lines, link);
    }

    private void add(List<Line> lines, Locale language, String label, @Nullable Object value) {
        if (value != null) {
            lines.add(new Line(translator.translate(language, label), value.toString()));
        }
    }

    /** A line break would end the subject and start another header. */
    private String subjectWith(Locale language, String subject, String courseTitle) {
        return translator.translate(language, subject, courseTitle.replaceAll(LINE_BREAKS, " "));
    }
}
