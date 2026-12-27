package com.backend.elearning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.order.model.OrderDetail;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Checks that the cached course lists follow every change of a promotion. */
@Import(CourseCacheTest.CacheTestConfig.class)
class CoursePriceCacheTest extends CourseApiTest {

    private static final int ENOUGH_FOR_BEST_SELLERS = 200;

    @Autowired
    private VietnamClock clock;

    @Test
    void cachedPricesFollowThePromotion() throws Exception {
        transaction.executeWithoutResult(_ -> {
            for (int i = 0; i < ENOUGH_FOR_BEST_SELLERS; i++) {
                entityManager.persist(OrderDetail.builder()
                        .course(entityManager.getReference(Course.class, courseId))
                        .build());
            }
        });
        String created =
                send(post("/api/v1/admin/promotions"), json(30, clock.now().plusDays(1)));
        Integer promotion = JsonPath.read(created, "$.data.id");
        expectPrice(200_000);
        // Shows that the lists come from the cache.
        updateCourse(course -> course.setPrice(100_000L));
        expectPrice(200_000);
        updateCourse(course -> course.setPrice(200_000L));

        send(post("/api/v1/admin/add/course/{course}/to/promotion/{id}", courseId, promotion), "");
        expectPrice(140_000);

        send(
                put("/api/v1/admin/promotions/{id}", promotion),
                json(50, clock.now().plusDays(1)));
        expectPrice(100_000);

        send(
                put("/api/v1/admin/promotions/{id}", promotion),
                json(50, clock.now().minusHours(1)));
        expectPrice(200_000);

        send(
                put("/api/v1/admin/promotions/{id}", promotion),
                json(50, clock.now().plusDays(1)));
        expectPrice(100_000);

        send(delete("/api/v1/admin/remove/course/{course}/from/promotion/{id}", courseId, promotion), "");
        expectPrice(200_000);
    }

    private String json(int percent, LocalDateTime end) {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return """
                {"name": "Sale", "discount_percent": %d, "start_time": "%s", "end_time": "%s"}
                """.formatted(percent, clock.now().minusDays(1).format(format), end.format(format));
    }

    private String send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(as("admin", "ADMIN")))
                .andExpect(jsonPath("$.message").value("success"))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private void expectPrice(int price) throws Exception {
        String category = transaction.execute(
                _ -> entityManager.find(Course.class, courseId).getCategory().getName());
        mockMvc.perform(get("/api/v1/courses/search").param("categoryName", category))
                .andExpect(jsonPath("$.data.content[0].discounted_price").value(price));
        mockMvc.perform(get("/api/v1/courses/category/{name}", category))
                .andExpect(jsonPath("$.data[0].discounted_price").value(price));
        mockMvc.perform(get("/api/v1/orders/beseller-courses"))
                .andExpect(jsonPath("$.data[?(@.id == %d)].discounted_price".formatted(courseId))
                        .value(price));
    }
}
