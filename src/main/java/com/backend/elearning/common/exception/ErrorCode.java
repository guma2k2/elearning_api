package com.backend.elearning.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {
    UNCATEGORIZED("internal_error", "Uncategorized error"),
    UNAUTHENTICATED("unauthenticated", "Unauthenticated", HttpStatus.UNAUTHORIZED),
    UNAUTHORIZED("unauthorized", "You don't have permission", HttpStatus.FORBIDDEN),
    BAD_REQUEST("bad_request", "Bad request"),
    TOO_MANY_REQUESTS("too_many_requests", "Too many requests. Try again in %s seconds", HttpStatus.TOO_MANY_REQUESTS),
    INVALID_TOKEN("invalid_token", "Invalid token", HttpStatus.UNAUTHORIZED),
    SESSION_NOT_FOUND("session_not_found", "This device is not logged in"),
    INVALID_EMAIL("invalid_email", "Invalid email"),
    INVALID_CODE("invalid_code", "Invalid verification code"),
    MFA_CHALLENGE_EXPIRED("mfa_challenge_expired", "This login has expired. Please log in again"),
    MFA_ALREADY_ENABLED("mfa_already_enabled", "Two-step login is already turned on"),
    MFA_NOT_ENABLED("mfa_not_enabled", "Two-step login is not turned on"),
    ACCOUNT_NOT_VERIFIED(
            "account_not_verified", "Your account is registered but you have to verify account by checking email"),
    ACCOUNT_ALREADY_VERIFIED("account_already_verified", "Account is already verified"),
    ACCOUNT_DISABLED("account_disabled", "This account has been deactivated"),
    INVALID_PROVIDER("invalid_provider", "Login with %s is not available"),
    INVALID_OAUTH_STATE(
            "invalid_oauth_state", "This login has expired or was started in another browser. Please try again"),
    SOCIAL_LOGIN_FAILED("social_login_failed", "Login with %s failed. Please try again"),
    OAUTH_EMAIL_NOT_VERIFIED("oauth_email_not_verified", "Your %s account has no verified email"),
    STAFF_PASSWORD_LOGIN_REQUIRED("staff_password_login_required", "Please log in with your email and password"),
    INVALID_SITE("invalid_site", "This website is not known"),
    AUTH_ERROR("auth_error", "Email or password is incorrect"),
    PASSWORD_POLICY_VIOLATED("password_policy_violated", "Password must %s"),
    ACCOUNT_LOCKED("account_locked", "Too many failed logins. Try again in %s seconds", HttpStatus.TOO_MANY_REQUESTS),
    CURRENT_PASSWORD_INCORRECT("current_password_incorrect", "Current password is incorrect"),
    INVALID_ENUM_VALUE("invalid_enum_value", "Invalid value '%s' for field '%s'. Allowed values: %s"),
    MAX_UPLOAD_SIZE_EXCEEDED("max_upload_size_exceeded", "Maximum upload size exceeded"),
    USER_NOT_FOUND("user_not_found", "User %s not found"),
    USER_EMAIL_DUPLICATED("user_email_duplicated", "Email %s already exists"),
    USER_IN_USE(
            "user_in_use",
            "User %s has courses or other records and cannot be deleted. Deactivate the account instead"),
    OWN_ACCOUNT_NOT_ALLOWED("own_account_not_allowed", "You cannot deactivate or delete your own account"),
    STUDENT_NOT_FOUND("student_not_found", "Student %s not found"),
    STUDENT_EMAIL_DUPLICATED("student_email_duplicated", "Student email %s already exists"),
    CATEGORY_NOT_FOUND("category_not_found", "Category %s not found"),
    PARENT_CATEGORY_NOT_FOUND("parent_category_not_found", "Parent category %s not found"),
    PARENT_CATEGORY_CANNOT_BE_ITSELF("parent_category_cannot_be_itself", "Parent category cannot be itself"),
    CATEGORY_NAME_DUPLICATED("category_name_duplicated", "Category name %s already exists"),
    CATEGORY_TOO_DEEP("category_too_deep", "Categories can have at most 2 levels"),
    CATEGORY_HAS_CHILDREN("category_has_children", "Category has children and cannot be deleted"),
    CATEGORY_HAS_COURSES("category_has_courses", "Category has courses and cannot be deleted"),
    COURSE_NOT_FOUND("course_not_found", "Course %s not found"),
    COURSE_TITLE_DUPLICATED("course_title_duplicated", "Course title already exists"),
    COURSE_ALREADY_ENROLLED("course_already_enrolled", "You are already enrolled in course %s"),
    COURSE_NOT_ENROLLED("course_not_enrolled", "You are not enrolled in course %s", HttpStatus.FORBIDDEN),
    COURSE_NOT_FREE("course_not_free", "Course %s must be purchased"),
    INVALID_COURSE_STATUS("invalid_course_status", "Course %s cannot change from %s to %s"),
    COURSE_NOT_READY("course_not_ready", "Course %s is missing: %s"),
    COURSE_UNDER_REVIEW("course_under_review", "Course %s is under review and cannot be edited"),
    COURSE_CONTENT_CHANGED(
            "course_content_changed", "Course %s was edited after you loaded it. Load it again before you approve it"),
    COURSE_HAS_SECTIONS("course_has_sections", "Course %s has sections and cannot be deleted"),
    COURSE_HAS_STUDENTS("course_has_students", "Course %s has students and cannot be deleted"),
    COURSE_IN_PROMOTION("course_in_promotion", "Course %s is in a promotion and cannot be deleted"),
    COURSE_HAS_CARTS("course_has_carts", "Course %s is in carts and cannot be deleted"),
    COURSE_ALREADY_PURCHASED("course_already_purchased", "Course %s has been purchased and cannot be deleted"),
    SECTION_NOT_FOUND("section_not_found", "Section %s not found"),
    SECTION_HAS_ITEMS("section_has_items", "Section %s has lectures or quizzes and cannot be deleted"),
    SECTION_IN_USE("section_in_use", "Section cannot be deleted"),
    LECTURE_NOT_FOUND("lecture_not_found", "Lecture %s not found"),
    LECTURE_HAS_NO_VIDEO("lecture_has_no_video", "Lecture %s has no video"),
    LECTURE_SECTION_MISMATCH("lecture_section_mismatch", "Section %s does not match"),
    QUIZ_NOT_FOUND("quiz_not_found", "Quiz %s not found"),
    QUESTION_NOT_FOUND("question_not_found", "Question %s not found"),
    QUESTION_IN_USE("question_in_use", "Question cannot be deleted"),
    INVALID_CORRECT_ANSWERS("invalid_correct_answers", "A %s choice question must have %s"),
    ANSWER_NOT_FOUND("answer_not_found", "Answer %s not found"),
    QUESTION_LECTURE_NOT_FOUND("question_lecture_not_found", "Question lecture %s not found"),
    QUESTION_ALREADY_ANSWERED("question_already_answered", "This question already has an answer"),
    LEARNING_COURSE_NOT_FOUND("learning_course_not_found", "Learning course %s not found"),
    LEARNING_LECTURE_NOT_FOUND("learning_lecture_not_found", "Learning lecture %s not found"),
    LEARNING_QUIZ_NOT_FOUND("learning_quiz_not_found", "Learning quiz %s not found"),
    NOTE_NOT_FOUND("note_not_found", "Note %s not found"),
    REVIEW_NOT_FOUND("review_not_found", "Review %s not found"),
    REVIEW_ALREADY_EXISTS("review_already_exists", "You have already reviewed course %s"),
    CART_NOT_FOUND("cart_not_found", "Cart %s not found"),
    COUPON_NOT_FOUND("coupon_not_found", "Coupon %s not found"),
    COUPON_CODE_DUPLICATED("coupon_code_duplicated", "Coupon code %s already exists"),
    COUPON_EXPIRED("coupon_expired", "Coupon %s is expired"),
    COUPON_INVALID_DATE_RANGE("coupon_invalid_date_range", "Start time must be before end time"),
    COUPON_HAS_ORDERS("coupon_has_orders", "Coupon has orders and cannot be deleted"),
    COUPON_USED_UP("coupon_used_up", "Coupon %s has no uses left"),
    COUPON_ALREADY_USED("coupon_already_used", "You have already used coupon %s"),
    PROMOTION_NOT_FOUND("promotion_not_found", "Promotion %s not found"),
    PROMOTION_INVALID_DATE_RANGE("promotion_invalid_date_range", "Start time must be before end time"),
    PROMOTION_CONFLICT("promotion_conflict", "Course is already part of a conflicting promotion"),
    PROMOTION_HAS_COURSES("promotion_has_courses", "This promotion has courses and cannot be deleted"),
    ORDER_NOT_FOUND("order_not_found", "Order %s not found"),
    ORDER_EXPIRED("order_expired", "Order %s has expired"),
    INVALID_ORDER_STATUS("invalid_order_status", "Order %s cannot change from %s to %s"),
    PAYMENT_NOT_FOUND("payment_not_found", "Payment %s not found"),
    PAYMENT_ALREADY_PROCESSED("payment_already_processed", "Payment for order %s has already been processed"),
    PAYMENT_NOT_REFUNDABLE("payment_not_refundable", "Payment %s has nothing to refund"),
    PAYMENT_INVALID("payment_invalid", "Payment could not be verified: %s"),
    PAYMENT_FAILED("payment_failed", "Transaction unsuccessful"),
    PAYMENT_UNDER_REVIEW("payment_under_review", "Your payment is being checked. Please do not pay again"),
    TRANSACTION_NOT_FOUND("transaction_not_found", "Transaction %s not found"),
    PAYMENT_NOT_IN_REVIEW("payment_not_in_review", "Payment %s is not waiting for a review"),
    PAYOUT_AMOUNT_CHANGED("payout_amount_changed", "The amount to pay is now %s"),
    PAYOUT_NOTHING_TO_PAY("payout_nothing_to_pay", "Instructor %s has nothing to be paid"),
    PAYOUT_ACCOUNT_MISSING("payout_account_missing", "Instructor %s has no bank account"),
    MEDIA_UPLOAD_FAILED("media_upload_failed", "Media operation failed"),
    MEDIA_STORAGE_FULL("media_storage_full", "There is not enough storage left for this file"),
    MEDIA_TYPE_NOT_ALLOWED("media_type_not_allowed", "File type %s is not allowed"),
    MEDIA_URL_NOT_ALLOWED("media_url_not_allowed", "This file address is not allowed"),
    VIDEO_NOT_FOUND("video_not_found", "Video %s not found"),
    VIDEO_NOT_UPLOADED("video_not_uploaded", "Video %s is not uploaded yet"),
    MAIL_SEND_FAILED("mail_send_failed", "Failed to send email"),
    EXPORT_FAILED("export_failed", "Failed to export data"),
    INVALID_MONTH("invalid_month", "Month must be between 1 and 12"),
    QUIZ_NOT_GRADABLE("quiz_not_gradable", "Quiz %s has no question that can be graded"),
    CERTIFICATE_NOT_AVAILABLE("certificate_not_available", "Course %s does not offer a certificate"),
    CERTIFICATE_NOT_READY("certificate_not_ready", "You still have %s items to finish in course %s"),
    CERTIFICATE_REVOKED("certificate_revoked", "Your certificate for course %s was revoked"),
    CERTIFICATE_NOT_FOUND("certificate_not_found", "Certificate %s not found"),
    NOTIFICATION_NOT_FOUND("notification_not_found", "Notification %s not found"),
    STUDENT_NAME_REQUIRED("student_name_required", "Add your first and last name to your profile first"),
    INVALID_INPUT("invalid_input", "%s"),
    ;

    private final String code;
    private final String message;
    private final String status;

    ErrorCode(String code, String message) {
        this(code, message, HttpStatus.BAD_REQUEST);
    }

    ErrorCode(String code, String message, HttpStatus status) {
        this.code = code;
        this.message = message;
        this.status = String.valueOf(status.value());
    }

    public String format(Object... args) {
        return String.format(message, args);
    }
}
