package com.backend.elearning.notification.internal;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MailConstant {

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Template {
        public static final String VERIFICATION_CODE = "mail/verification-code";
        public static final String SOCIAL_WELCOME = "mail/social-welcome";
        public static final String EMAIL_CHANGE = "mail/email-change";
        public static final String MFA_ENABLED = "mail/mfa-enabled";
        public static final String NOTIFICATION = "mail/notification";
    }

    /** Keys of the texts in {@code resources/messages}. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Subject {
        public static final String VERIFICATION_CODE = "mail.subject.verification_code";
        public static final String SOCIAL_WELCOME = "mail.subject.social_welcome";
        public static final String EMAIL_CHANGE = "mail.subject.email_change";
        public static final String MFA_ENABLED = "mail.subject.mfa_enabled";
        public static final String PURCHASE_COMPLETED = "mail.subject.purchase_completed";
        public static final String NEW_QUESTION = "mail.subject.new_question";
        public static final String NEW_ANSWER = "mail.subject.new_answer";
        public static final String COURSE_APPROVED = "mail.subject.course_approved";
        public static final String COURSE_REFUSED = "mail.subject.course_refused";
        public static final String COURSE_TAKEN_DOWN = "mail.subject.course_taken_down";
        public static final String REFUND = "mail.subject.refund";
        public static final String PAYMENT_REVIEW = "mail.subject.payment_review";
        public static final String TRANSACTION = "mail.subject.transaction";
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Variable {
        public static final String CODE = "code";
        public static final String EMAIL = "email";
        public static final String PASSWORD = "password";
        public static final String PROVIDER = "provider";
        public static final String HEADING = "heading";
        public static final String LINES = "lines";
        public static final String LINK = "link";
    }

    /** Keys of the texts in {@code resources/messages}. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Label {
        public static final String COURSE = "mail.label.course";
        public static final String LECTURE = "mail.label.lecture";
        public static final String QUESTION = "mail.label.question";
        public static final String WRITTEN_BY = "mail.label.written_by";
        public static final String MESSAGE = "mail.label.message";
        public static final String REASON = "mail.label.reason";
        public static final String AMOUNT = "mail.label.amount";
        public static final String ORDER = "mail.label.order";
        public static final String PAYMENT = "mail.label.payment";
        public static final String TRANSACTION = "mail.label.transaction";
    }

    /** What an admin can write in the links of {@link NotificationLinks}. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Placeholder {
        public static final String COURSE_ID = "{course_id}";
        public static final String COURSE_SLUG = "{course_slug}";
        public static final String LECTURE_ID = "{lecture_id}";
        public static final String QUESTION_ID = "{question_id}";
        public static final String KIND = "{kind}";
    }
}
