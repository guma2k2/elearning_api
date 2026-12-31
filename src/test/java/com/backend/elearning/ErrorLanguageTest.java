package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.identity.internal.SignInSites;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Every error follows Accept-Language, and its code never does (spec 017, rules 21 to 27). */
@ExtendWith(OutputCaptureExtension.class)
class ErrorLanguageTest extends CourseApiTest {

    // The first language is not supported, so a filter that reads the header itself would answer in English.
    private static final String VIETNAMESE = "fr,vi;q=0.5";
    private static final String QUESTIONS = "/api/v1/admin/questions";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String CALLBACK = "/api/v1/payments/vn-pay-callback";
    private static final String IPN = "/api/v1/payments/vn-pay-ipn";

    @Test
    void businessErrors() throws Exception {
        expectError(
                () -> get("/api/v1/admin/courses/{id}", UNKNOWN_ID).with(asStaff(owner)),
                ErrorCode.COURSE_NOT_FOUND,
                "Course 999999 not found",
                "Không tìm thấy khóa học 999999");
    }

    @Test
    void errorsOfTheSecurityFilters() throws Exception {
        expectError(
                () -> get("/api/v1/admin/courses/1"),
                ErrorCode.UNAUTHENTICATED,
                "Unauthenticated",
                "Bạn chưa đăng nhập");
        expectError(
                () -> get("/api/v1/admin/courses/1").header(HttpHeaders.AUTHORIZATION, "Bearer bad"),
                ErrorCode.INVALID_TOKEN,
                "Invalid token",
                "Token không hợp lệ");
        expectError(
                () -> get("/api/v1/admin/courses/1").with(as(otherStudent, "STUDENT")),
                ErrorCode.UNAUTHORIZED,
                "You don't have permission",
                "Bạn không có quyền thực hiện thao tác này");
    }

    @Test
    void theWordsInsideAMessage() throws Exception {
        updateCourse(course -> {
            course.setStatus(CourseStatus.UNPUBLISHED);
            course.setImageId(null);
            course.setDescription(" ");
        });
        expectError(
                () -> post("/api/v1/admin/courses/{id}/submit", courseId).with(asStaff(owner)),
                ErrorCode.COURSE_NOT_READY,
                "Course %s is missing: image, description".formatted(courseId),
                "Khóa học %s còn thiếu: ảnh, mô tả".formatted(courseId));
        expectError(
                () -> json(post(QUESTIONS), question("SINGLE_CHOICE")).with(asStaff(owner)),
                ErrorCode.INVALID_CORRECT_ANSWERS,
                "A single choice question must have exactly 1 correct answer",
                "Câu hỏi một lựa chọn phải có đúng 1 đáp án đúng");
        expectError(
                () -> json(post(QUESTIONS), question("MULTIPLE_CHOICE")).with(asStaff(owner)),
                ErrorCode.INVALID_CORRECT_ANSWERS,
                "A multiple choice question must have at least 2 correct answers",
                "Câu hỏi nhiều lựa chọn phải có ít nhất 2 đáp án đúng");
        expectError(
                () -> get(CALLBACK).param("vnp_TxnRef", "1").with(as(otherStudent, "STUDENT")),
                ErrorCode.PAYMENT_INVALID,
                "Payment could not be verified: Invalid signature",
                "Không xác minh được thanh toán: Chữ ký không hợp lệ");
    }

    @Test
    void aWeakPassword() throws Exception {
        expectError(
                () -> json(post("/api/v1/auth/register").header(SignInSites.HEADER, STUDENT_SITE), """
                        {"email": "weak@example.com", "first_name": "An", "last_name": "Le", "password": "%s"}""".formatted(
                                "ế".repeat(25))),
                ErrorCode.PASSWORD_POLICY_VIOLATED,
                "Password must take at most 72 bytes",
                "Mật khẩu phải chiếm tối đa 72 byte");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "{\"email\": tru}", "{\"email\": \"a\"", "[]", "nothing"})
    void brokenJson(String body, CapturedOutput output) throws Exception {
        expectError(
                () -> json(post(LOGIN), body),
                ErrorCode.BAD_REQUEST,
                "The request body is missing or is not valid JSON",
                "Nội dung gửi lên bị thiếu hoặc không phải JSON hợp lệ");
        assertThat(output).contains("Request body not readable: ");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
                    {"quiz_id": "abc"}                                          | quiz_id
                    {"quiz_id": 99999999999999999999}                           | quiz_id
                    {"quiz_id": {}}                                             | quiz_id
                    {"answers": 1}                                              | answers
                    {"answers": [{"correct": true}, {"correct": "maybe"}]}      | answers[1].correct
                    """)
    void aFieldWithTheWrongType(String body, String field, CapturedOutput output) throws Exception {
        expectError(
                () -> json(post(QUESTIONS), body).with(asStaff(owner)),
                ErrorCode.BAD_REQUEST,
                "Invalid value for field '%s'".formatted(field),
                "Giá trị của trường '%s' không hợp lệ".formatted(field));
        assertThat(output).contains("Request body not readable: ");
    }

    @Test
    void anUnknownEnumValueAndAParameterWithTheWrongType() throws Exception {
        expectError(
                () -> json(post(QUESTIONS), """
                        {"type": "OPEN"}""").with(asStaff(owner)),
                ErrorCode.INVALID_ENUM_VALUE,
                "Invalid value 'OPEN' for field 'type'. Allowed values: SINGLE_CHOICE, MULTIPLE_CHOICE",
                "Giá trị 'OPEN' của trường 'type' không hợp lệ. Các giá trị được phép: SINGLE_CHOICE, MULTIPLE_CHOICE");
        expectError(
                () -> get("/api/v1/admin/courses/abc").with(asStaff(owner)),
                ErrorCode.BAD_REQUEST,
                "Invalid value for parameter 'id'",
                "Giá trị của tham số 'id' không hợp lệ");
    }

    @Test
    void aTimeWithAnOffset(CapturedOutput output) throws Exception {
        expectError(
                () -> json(post("/api/v1/admin/coupons"), """
                        {"code": "TET", "discount_percent": 5, "max_uses": 1, "start_time": "2027-02-01T00:00:00Z"}""").with(as(owner, "ADMIN")),
                ErrorCode.BAD_REQUEST,
                "Invalid value for field 'start_time'",
                "Giá trị của trường 'start_time' không hợp lệ");
        expectError(
                () -> get("/api/v1/statistic/course?from=2027-02-01T00:00:00Z&to=2027-02-02T00:00:00")
                        .with(asStaff(owner)),
                ErrorCode.BAD_REQUEST,
                "Invalid value for parameter 'from'",
                "Giá trị của tham số 'from' không hợp lệ");
        assertThat(output).contains("Request parameter not readable: ");
    }

    @Test
    void validation(CapturedOutput output) throws Exception {
        String longTitle = """
                {"title": "%s", "type": "SINGLE_CHOICE", "quiz_id": 1, "answers": []}""".formatted("a".repeat(2001));
        expectError(
                () -> json(post(QUESTIONS), longTitle).with(asStaff(owner)),
                ErrorCode.BAD_REQUEST,
                "title must have at most 2000 characters",
                "title phải có tối đa 2000 ký tự");
        assertThat(output).contains("Validation error: title: Size").doesNotContain("phải có tối đa");
    }

    @Test
    void validationWithAValueAndWithoutATextOfItsOwn() throws Exception {
        expectError(
                () -> get("/api/v1/admin/courses/paging").param("pageNum", "-1").with(asStaff(owner)),
                ErrorCode.BAD_REQUEST,
                "pageNum must be at least 0",
                "pageNum phải từ 0 trở lên");
        expectError(
                () -> json(post("/api/v1/payments/sepay"), "{}").with(as(otherStudent, "STUDENT")),
                ErrorCode.BAD_REQUEST,
                "must not be null",
                "không được để trống");
        expectError(
                () -> json(put("/api/v1/students/profile"), """
                        {"id": 1, "timezone": "GMT+7"}""").with(as(otherStudent, "STUDENT")),
                ErrorCode.BAD_REQUEST,
                "timezone must be a time zone name such as Asia/Ho_Chi_Minh",
                "timezone phải là tên múi giờ, chẳng hạn Asia/Ho_Chi_Minh");
    }

    @Test
    void thePaymentGatewayGetsTheSameAnswerInEveryLanguage() throws Exception {
        for (String language : new String[] {"vi", "en", "fr"}) {
            mockMvc.perform(get(IPN).param("vnp_TxnRef", "1").header(HttpHeaders.ACCEPT_LANGUAGE, language))
                    .andExpect(content().string("{\"RspCode\":\"97\",\"Message\":\"Invalid signature\"}"));
        }
    }

    private String question(String type) {
        return """
                {"title": "Title", "type": "%s", "quiz_id": %d, "answers": [{"answer_text": "A", "correct": false}]}""".formatted(type, quizId);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private void expectError(Request request, ErrorCode errorCode, String english, String vietnamese) throws Exception {
        expectMessage(mockMvc.perform(request.create()), errorCode, english);
        expectMessage(
                mockMvc.perform(request.create().header(HttpHeaders.ACCEPT_LANGUAGE, VIETNAMESE)),
                errorCode,
                vietnamese);
    }

    private void expectMessage(ResultActions result, ErrorCode errorCode, String message) throws Exception {
        result.andReturn().getResponse().setDefaultCharacterEncoding(StandardCharsets.UTF_8.name());
        expectError(result, errorCode.getStatus(), errorCode);
        result.andExpect(jsonPath("$.message").value(message));
    }

    @FunctionalInterface
    private interface Request {
        MockHttpServletRequestBuilder create();
    }
}
