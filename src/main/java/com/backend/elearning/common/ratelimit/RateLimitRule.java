package com.backend.elearning.common.ratelimit;

public enum RateLimitRule {
    LOGIN,
    MFA_LOGIN,
    MFA_SETTINGS,
    STAFF_CREDENTIALS,
    VERIFY_CODE,
    SEND_CODE,
    STUDENT_PASSWORD_CHANGE,
    STUDENT_EMAIL_CHANGE_REQUEST,
    STUDENT_EMAIL_CHANGE_CONFIRM,
    UPLOAD,
    AUTH_IP
}
