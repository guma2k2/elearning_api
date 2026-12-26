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
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Subject {
        public static final String VERIFICATION_CODE = "Account Verification";
        public static final String SOCIAL_WELCOME = "Your new account";
        public static final String EMAIL_CHANGE = "Confirm your email change";
        public static final String MFA_ENABLED = "Two-step login is turned on";
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Variable {
        public static final String CODE = "code";
        public static final String EMAIL = "email";
        public static final String PASSWORD = "password";
        public static final String PROVIDER = "provider";
    }
}
