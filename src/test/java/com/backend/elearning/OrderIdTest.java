package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.util.UriComponentsBuilder;

/** Checks that the ids of orders and payments are UUIDs in every API that takes or returns one. */
class OrderIdTest extends PurchaseApiTest {

    private static final String ORDERS = "/api/v1/admin/orders/paging";
    private static final String STATUS = "/api/v1/admin/orders/{id}/status";
    private static final String REFUNDED = "/api/v1/admin/payments/{id}/refunded";

    @Test
    void newIdsAreTimeOrderedUuids() throws Exception {
        UUID order = placeOrder(null, courseId);

        assertThat(order.version()).isEqualTo(7);
        assertThat(payment(order).getId().version()).isEqualTo(7);
    }

    @Test
    void theOrderIdWorksInEveryStep() throws Exception {
        UUID order = placeOrder(null, courseId);

        requestPaymentLink(order).andExpect(jsonPath("$.status").value("200"));
        mockMvc.perform(get(ORDERS)
                        .param("orderId", order.toString())
                        .param("date", order(order).getCreatedAt().toLocalDate().toString())
                        .with(ADMIN))
                .andExpect(jsonPath("$.data.total_elements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(order.toString()));
        pay(order, PAID);

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        mockMvc.perform(get("/api/v1/orders/user").with(as(student, "STUDENT")))
                .andExpect(jsonPath("$.data[0].id").value(order.toString()));
        assertThat(enrollments(student, courseId)).isEqualTo(1);
    }

    @Test
    void anAdminCanCancelAnOrderByItsId() throws Exception {
        UUID order = placeOrder(null, courseId);

        cancel(order.toString()).andExpect(jsonPath("$.status").value("204"));

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.FAILURE);
    }

    @Test
    void theOrderInfoForVnPayHasNoHyphens() throws Exception {
        UUID order = placeOrder(null, courseId);

        String url = JsonPath.read(body(requestPaymentLink(order)), "$.data.payment_url");

        assertThat(UriComponentsBuilder.fromUriString(url).build().getQueryParams())
                .extractingByKey("vnp_OrderInfo")
                .isEqualTo(List.of(order.toString().replace("-", "")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"5", "not-a-uuid"})
    void aMalformedIdIsABadRequest(String id) throws Exception {
        expectError(cancel(id), "400", ErrorCode.BAD_REQUEST);
        expectError(mockMvc.perform(put(REFUNDED, id).with(ADMIN)), "400", ErrorCode.BAD_REQUEST);
        expectError(mockMvc.perform(get(ORDERS).param("orderId", id).with(ADMIN)), "400", ErrorCode.BAD_REQUEST);
        expectError(requestLink("\"" + id + "\"", student), "400", ErrorCode.BAD_REQUEST);
    }

    @Test
    void aNumberIsNoLongerAnOrderId() throws Exception {
        expectError(requestLink("5", student), "400", ErrorCode.BAD_REQUEST);
    }

    @Test
    void anUnknownIdIsNotFound() throws Exception {
        String unknown = UUID.randomUUID().toString();

        expectError(cancel(unknown), "400", ErrorCode.ORDER_NOT_FOUND);
        expectError(mockMvc.perform(put(REFUNDED, unknown).with(ADMIN)), "400", ErrorCode.PAYMENT_NOT_FOUND);
        expectError(requestLink("\"" + unknown + "\"", student), "400", ErrorCode.PAYMENT_NOT_FOUND);
    }

    @Test
    void anotherStudentCannotPayTheOrder() throws Exception {
        UUID order = placeOrder(null, courseId);

        expectError(requestLink("\"" + order + "\"", enrolledStudent), "400", ErrorCode.PAYMENT_NOT_FOUND);
    }

    private ResultActions cancel(String id) throws Exception {
        return mockMvc.perform(put(STATUS, id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\": \"FAILURE\", \"reason\": \"Cancelled\"}")
                .with(ADMIN));
    }

    private ResultActions requestLink(String orderIdJson, String caller) throws Exception {
        return mockMvc.perform(post("/api/v1/payments/vn-pay")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"order_id\": %s}".formatted(orderIdJson))
                .with(as(caller, "STUDENT")));
    }
}
