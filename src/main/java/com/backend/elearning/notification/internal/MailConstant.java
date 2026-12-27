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

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Subject {
        public static final String VERIFICATION_CODE = "Account Verification";
        public static final String SOCIAL_WELCOME = "Your new account";
        public static final String EMAIL_CHANGE = "Confirm your email change";
        public static final String MFA_ENABLED = "Two-step login is turned on";
        public static final String PURCHASE_COMPLETED = "Your purchase is complete";
        public static final String NEW_QUESTION = "New question in %s";
        public static final String NEW_ANSWER = "New answer in %s";
        public static final String COURSE_APPROVED = "Your course was approved: %s";
        public static final String COURSE_REFUSED = "Your course was refused: %s";
        public static final String COURSE_TAKEN_DOWN = "Your course was taken down: %s";
        public static final String REFUND = "A payment has to be refunded";
        public static final String PAYMENT_REVIEW = "A payment has to be reviewed";
        public static final String TRANSACTION = "A transaction has to be handled";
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

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Label {
        public static final String COURSE = "Course";
        public static final String LECTURE = "Lecture";
        public static final String QUESTION = "Question";
        public static final String WRITTEN_BY = "Written by";
        public static final String MESSAGE = "Message";
        public static final String REASON = "Reason";
        public static final String AMOUNT = "Amount";
        public static final String ORDER = "Order";
        public static final String PAYMENT = "Payment";
        public static final String TRANSACTION = "Transaction";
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
