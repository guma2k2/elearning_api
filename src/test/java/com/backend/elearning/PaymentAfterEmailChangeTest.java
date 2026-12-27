package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.order.model.EOrderStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** A payment belongs to a student, whatever their email is now. */
class PaymentAfterEmailChangeTest extends PurchaseApiTest {

    private String oldEmail;
    private String newEmail;

    @BeforeEach
    void chooseEmails() {
        oldEmail = student;
        newEmail = "new-" + student;
    }

    @Test
    void theOrderCanStillBePaid() throws Exception {
        UUID order = placeOrder(null, courseId);
        changeEmail();

        requestLinkAs(newEmail, order).andExpect(jsonPath("$.status").value("200"));
        pay(order, PAID);

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(enrollments(newEmail, courseId)).isEqualTo(1);
    }

    @Test
    void anotherStudentWithTheOldEmailCannotUseTheOrder() throws Exception {
        UUID order = placeOrder(null, courseId);
        changeEmail();
        transaction.executeWithoutResult(_ -> entityManager.persist(Student.builder()
                .email(oldEmail)
                .password("password")
                .active(true)
                .build()));

        expectError(requestLinkAs(oldEmail, order), "400", ErrorCode.PAYMENT_NOT_FOUND);

        assertThat(body(mockMvc.perform(get("/api/v1/orders/user").with(as(oldEmail, "STUDENT")))))
                .doesNotContain(order.toString());
    }

    @Test
    void adminsSeeTheNewEmail() throws Exception {
        UUID reviewed = placeOrder(null, courseId);
        pay(reviewed, "07");
        UUID refunded = placeOrder(null, courseId);
        UUID bought = placeOrder(null, courseId);
        pay(bought, PAID);
        pay(refunded, PAID);
        changeEmail();

        assertThat(emailInList("reviews", reviewed)).containsExactly(newEmail);
        assertThat(emailInList("refunds", refunded)).containsExactly(newEmail);
    }

    private void changeEmail() {
        transaction.executeWithoutResult(_ -> findStudent(oldEmail).setEmail(newEmail));
    }

    private ResultActions requestLinkAs(String email, UUID order) throws Exception {
        return mockMvc.perform(post("/api/v1/payments/vn-pay")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"order_id\": \"%s\"}".formatted(order))
                .with(as(email, "STUDENT")));
    }

    private List<String> emailInList(String list, UUID order) throws Exception {
        String response = body(mockMvc.perform(
                get("/api/v1/admin/payments/" + list).param("pageSize", "1000").with(ADMIN)));
        return JsonPath.read(response, "$.data.content[?(@.order_id == '%s')].student_email".formatted(order));
    }
}
