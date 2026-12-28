package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Shared steps for what instructors earn and how they are paid (spec 013). The current month is January 2027. */
abstract class PayoutApiTest extends PurchaseApiTest {

    protected static final String SHARE = "/api/v1/admin/settings/revenue-share";
    protected static final String DUE = "/api/v1/admin/payouts/due";
    protected static final String ADMIN_PAYOUTS = "/api/v1/admin/payouts";
    protected static final String ACCOUNT = "/api/v1/payouts/account";
    protected static final String BALANCE = "/api/v1/payouts/balance";
    protected static final String EARNINGS = "/api/v1/payouts/earnings";
    protected static final String PAYOUTS = "/api/v1/payouts";
    protected static final LocalDateTime IN_DECEMBER = LocalDateTime.of(2026, 12, 31, 23, 59, 59);
    protected static final LocalDateTime IN_NOVEMBER = LocalDateTime.of(2026, 11, 5, 8, 0);

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected Long adminId;
    protected RequestPostProcessor admin;

    @BeforeEach
    void saveAdmin() {
        String email = "admin-" + code;
        transaction.executeWithoutResult(_ -> entityManager.persist(User.builder()
                .email(email)
                .firstName("Ad")
                .lastName("Min")
                .active(true)
                .role(ERole.ROLE_ADMIN)
                .build()));
        adminId = idOf(email);
        admin = as(email, "ADMIN");
    }

    /** The lists show the rows of every test, and other test classes use the same database. */
    @BeforeEach
    @AfterEach
    void deletePayouts() {
        jdbcTemplate.execute("delete from instructor_earning");
        jdbcTemplate.execute("delete from payout");
        jdbcTemplate.execute("delete from payout_account");
        jdbcTemplate.execute("delete from setting");
    }

    protected Long idOf(String staffEmail) {
        return jdbcTemplate.queryForObject("select id from \"user\" where email = ?", Long.class, staffEmail);
    }

    protected static RequestPostProcessor instructor(String email) {
        return as(email, "INSTRUCTOR");
    }

    protected Long priced(long price) {
        updateCourse(course -> course.setPrice(price));
        return courseId;
    }

    protected Long newCourseOf(String instructor, long price) {
        String buyer = student;
        Long course = newCourse(price);
        updateCourse(saved -> saved.setUser(entityManager.find(User.class, idOf(instructor))));
        student = buyer;
        return course;
    }

    /** An unpaid earning of a course that was sold for twice as much. */
    protected Long earn(String instructor, long amount, LocalDateTime earnedAt) {
        Long detailId = transaction.execute(_ -> {
            Order order = Order.builder()
                    .student(findStudent(student))
                    .status(EOrderStatus.SUCCESS)
                    .build();
            entityManager.persist(order);
            OrderDetail detail = OrderDetail.builder()
                    .order(order)
                    .course(entityManager.getReference(Course.class, courseId))
                    .price(amount * 2)
                    .finalPrice(amount * 2)
                    .build();
            entityManager.persist(detail);
            return detail.getId();
        });
        return jdbcTemplate.queryForObject("""
                insert into instructor_earning (instructor_id, order_detail_id, final_price, percent, amount, earned_at)
                values (?, ?, ?, 50, ?, ?) returning id""", Long.class, idOf(instructor), detailId, amount * 2, amount, earnedAt);
    }

    protected void saveAccount(String instructor, String accountNumber) {
        jdbcTemplate.update("""
                insert into payout_account (instructor_id, bank_name, account_number, account_name, updated_at)
                values (?, 'TPBank', ?, 'NGUYEN VAN A', now())
                on conflict (instructor_id) do update set account_number = excluded.account_number""", idOf(instructor), accountNumber);
    }

    protected List<Map<String, Object>> earningsOf(String instructor) {
        return jdbcTemplate.queryForList("""
                select final_price, percent, amount, earned_at, payout_id
                from instructor_earning where instructor_id = ? order by id""", idOf(instructor));
    }

    protected ResultActions changeShare(Object percent) throws Exception {
        return send(put(SHARE), "{\"instructor_percent\": %s}".formatted(percent), admin);
    }

    protected ResultActions markPaid(String instructor, String month, Object amount) throws Exception {
        return markPaid(admin, idOf(instructor), month, amount);
    }

    protected ResultActions markPaid(RequestPostProcessor caller, Long instructorId, String month, Object amount)
            throws Exception {
        return send(post(ADMIN_PAYOUTS), """
                {"instructor_id": %d, "month": "%s", "amount": %s, "reference": "FT27032000001"}
                """.formatted(instructorId, month, amount), caller);
    }

    protected ResultActions send(MockHttpServletRequestBuilder request, String json, RequestPostProcessor caller)
            throws Exception {
        return mockMvc.perform(
                request.contentType(MediaType.APPLICATION_JSON).content(json).with(caller));
    }

    protected ResultActions view(String path, RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(get(path).with(caller));
    }

    protected static <T> T data(ResultActions result) throws Exception {
        return JsonPath.read(body(result.andExpect(jsonPath("$.status").value("200"))), "$.data");
    }

    protected static List<Map<String, Object>> content(ResultActions result) throws Exception {
        return JsonPath.read(body(result.andExpect(jsonPath("$.status").value("200"))), "$.data.content");
    }

    /** Sends a valid request as every caller who may not use the endpoint. */
    protected void expectOnlyFor(String allowedRole, HttpMethod method, String path, String json) throws Exception {
        for (String role : List.of("STUDENT", "INSTRUCTOR", "ADMIN")) {
            if (!role.equals(allowedRole)) {
                expectError(
                        send(MockMvcRequestBuilders.request(method, path), json, as(owner, role)),
                        "403",
                        ErrorCode.UNAUTHORIZED);
            }
        }
        expectError(
                send(MockMvcRequestBuilders.request(method, path), json, anonymous()),
                "401",
                ErrorCode.UNAUTHENTICATED);
    }

    protected int count(String table) {
        return jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
    }

    protected void assertNothingPaid() {
        assertThat(count("payout")).isZero();
        assertThat(count("instructor_earning where payout_id is not null")).isZero();
    }
}
