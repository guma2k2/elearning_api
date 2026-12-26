package com.backend.elearning.common.ratelimit;

public enum RateLimitRule {
    LOGIN,
    STAFF_CREDENTIALS,
    VERIFY_CODE,
    SEND_CODE,
    UPLOAD,
    AUTH_IP
}
