package com.backend.elearning.common.constant;

public final class Constants {

    public final class AUTH {
        public static final String AUTHORIZATION_HEADER = "Authorization";
        public static final String BEARER_TOKEN = "Bearer ";
        public static final String SCOPES = "scopes";
        public static final String SESSION_ID = "sid";
        /** SePay sends its own API key in the Authorization header. */
        public static final String SEPAY_WEBHOOK_PATH = "/api/v1/payments/sepay-webhook";
    }

    public final class ERROR_CODE {
        public static final String REQUEST_NOT_VALID = "REQUEST_NOT_VALID";
        public static final String USER_NOT_FOUND = "USER_NOT_FOUND";
        public static final String CART_NOT_FOUND = "CART_NOT_FOUND";
        public static final String ORDER_NOT_FOUND = "ORDER_NOT_FOUND";
        public static final String CATEGORY_NOT_FOUND = "CATEGORY_NOT_FOUND";
        public static final String QUESTION_NOT_FOUND = "QUESTION_NOT_FOUND";
        public static final String COURSE_NOT_FOUND = "COURSE_NOT_FOUND";
        public static final String COURSE_HAD_SECTION = "COURSE_HAD_SECTION";
        public static final String COURSE_HAD_STUDENT = "COURSE_HAD_STUDENT";
        public static final String COURSE_HAD_CART = "COURSE_HAD_CART";
        public static final String COURSE_HAD_BEEN_BOUGHT = "COURSE_HAD_BEEN_BOUGHT";
        public static final String NOTE_NOT_FOUND = "NOTE_NOT_FOUND";
        public static final String LECTURE_NOT_FOUND = "LECTURE_NOT_FOUND";
        public static final String SECTION_NOT_FOUND = "SECTION_NOT_FOUND";
        public static final String QUIZ_NOT_FOUND = "QUIZ_NOT_FOUND";
        public static final String PARENT_CATEGORY_NOT_FOUND = "PARENT_CATEGORY_NOT_FOUND";
        public static final String PARENT_CATEGORY_CANNOT_BE_ITSELF = "PARENT_CATEGORY_CANNOT_BE_ITSELF";
        public static final String STUDENT_NOT_FOUND = "STUDENT_NOT_FOUND";
        public static final String CATEGORY_NAME_DUPLICATED = "CATEGORY_NAME_DUPLICATED";
        public static final String COURSE_TITLE_DUPLICATED = "COURSE_TITLE_DUPLICATED";
        public static final String USER_EMAIL_DUPLICATED = "USER_EMAIL_DUPLICATED";
        public static final String STUDENT_EMAIL_DUPLICATED = "STUDENT_EMAIL_DUPLICATED";
        public static final String COUPON_CODE_DUPLICATED = "COUPON_CODE_DUPLICATED";
        public static final String LECTURE_SECTION_NOT_SAME = "LECTURE_SECTION_NOT_SAME";
        public static final String COUPON_NOT_FOUND = "COUPON_NOT_FOUND";
        public static final String COUPON_IS_EXPIRED = "COUPON_IS_EXPIRED";
        public static final String AUTH_ERROR = "AUTH_ERROR";
        public static final String FIELD_INVALID_VALUE = "FIELD_INVALID_VALUE";
        public static final String ENUM_VALUE_NOT_VALID = "ENUM_VALUE_NOT_VALID";
    }

    public final class PageableConstant {
        public static final String DEFAULT_PAGE_SIZE = "20";
        public static final String DEFAULT_COURSE_PAGE_SIZE = "10";
        public static final String DEFAULT_PAGE_SIZE_REVIEW = "4";
        public static final String DEFAULT_PAGE_NUMBER = "0";

        public static final int MAX_PAGE_SIZE = 50;
        public static final String INVALID_PAGE_NUMBER = "pageNum must be at least 0";
        public static final String INVALID_PAGE_SIZE = "pageSize must be from 1 to 50";

        public static final String DEFAULT_SORT_DIR = "desc";
    }
}
