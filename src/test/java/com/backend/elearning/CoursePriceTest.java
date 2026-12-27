package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.backend.elearning.course.model.Course;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.order.model.Promotion;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The price of a course during a promotion, in every API that shows it. */
class CoursePriceTest extends PurchaseApiTest {

    private static final int ENOUGH_FOR_BEST_SELLERS = 200;

    @Test
    void everyCourseApiShowsThePromotionPrice() throws Exception {
        showInEveryApi();
        assertPrices(200_000, 200_000);

        createRunningPromotion(30, courseId);

        assertPrices(200_000, 140_000);
    }

    @Test
    void discountIsRoundedDown() throws Exception {
        updateCourse(course -> course.setPrice(99_999L));
        createRunningPromotion(33, courseId);

        assertThat(details()).containsEntry("discounted_price", 67_000);
    }

    @Test
    void promotionAppliesFromTheStartUntilJustBeforeTheEnd() throws Exception {
        LocalDateTime end = NOW.plusHours(1);
        createPromotion(50, NOW, end, courseId);

        assertThat(details()).containsEntry("discounted_price", 100_000);
        setTime(end.minusNanos(1000));
        assertThat(details()).containsEntry("discounted_price", 100_000);
        setTime(end);
        assertThat(details()).containsEntry("discounted_price", 200_000);
        setTime(NOW.minusNanos(1000));
        assertThat(details()).containsEntry("discounted_price", 200_000);
    }

    @Test
    void freeCourseStaysAtZero() throws Exception {
        showInEveryApi();
        updateCourse(course -> {
            course.setFree(true);
            course.setPrice(null);
        });
        createRunningPromotion(30, courseId);

        assertPrices(0, 0);
    }

    @Test
    void completePromotionMakesTheCourseCostNothing() throws Exception {
        createRunningPromotion(100, courseId);

        assertThat(details()).containsEntry("price", 200_000).containsEntry("discounted_price", 0);
    }

    @Test
    void higherPercentageWinsInOldDataWithAnOverlap() throws Exception {
        transaction.executeWithoutResult(_ -> List.of(20, 40, 30)
                .forEach(percent -> entityManager.persist(Promotion.builder()
                        .name("Old")
                        .discountPercent(percent)
                        .startTime(NOW.minusDays(1))
                        .endTime(NOW.plusDays(1))
                        .courses(Set.of(entityManager.getReference(Course.class, courseId)))
                        .build())));

        assertThat(details()).containsEntry("discounted_price", 120_000);
    }

    @Test
    void courseResponsesHaveNoNewFields() throws Exception {
        showInEveryApi();
        createRunningPromotion(30, courseId);

        assertThat(cards().get("search"))
                .containsOnlyKeys(
                        "id",
                        "title",
                        "headline",
                        "level",
                        "slug",
                        "total_duration_course",
                        "total_lectures",
                        "average_rating",
                        "rating_count",
                        "image",
                        "price",
                        "discounted_price",
                        "free",
                        "created_by");
        assertThat(details())
                .containsOnlyKeys(
                        "id",
                        "title",
                        "headline",
                        "slug",
                        "objectives",
                        "requirements",
                        "target_audiences",
                        "description",
                        "level",
                        "image",
                        "created_at",
                        "updated_at",
                        "free",
                        "price",
                        "discounted_price",
                        "status",
                        "category_id",
                        "rating_count",
                        "average_rating",
                        "total_lecture_course",
                        "total_duration_course",
                        "created_by",
                        "sections",
                        "user",
                        "learning",
                        "breadcrumb",
                        "reason");
    }

    @Test
    void staffListDoesNotChange() throws Exception {
        createRunningPromotion(30, courseId);

        String response =
                body(mockMvc.perform(get("/api/v1/admin/courses/paging").with(as(owner, "INSTRUCTOR"))));

        assertThat(JsonPath.<Integer>read(response, "$.data.content[0].price")).isEqualTo(200_000);
        assertThat(JsonPath.<Integer>read(response, "$.data.content[0].discounted_price"))
                .isZero();
    }

    private void showInEveryApi() throws Exception {
        transaction.executeWithoutResult(_ -> {
            enroll(student);
            entityManager.persist(Student.builder()
                    .email(cartOwner())
                    .password("")
                    .active(true)
                    .emailVerified(true)
                    .build());
            for (int i = 0; i < ENOUGH_FOR_BEST_SELLERS; i++) {
                entityManager.persist(OrderDetail.builder()
                        .course(entityManager.getReference(Course.class, courseId))
                        .build());
            }
        });
        mockMvc.perform(post("/api/v1/carts/add-to-cart/course/{id}", courseId).with(as(cartOwner(), "STUDENT")));
    }

    private void assertPrices(int price, int discountedPrice) throws Exception {
        Map<String, Map<String, Object>> courses = cards();
        courses.put("details", details());
        assertThat(courses)
                .hasSize(6)
                .allSatisfy((_, course) -> assertThat(course)
                        .containsEntry("price", price)
                        .containsEntry("discounted_price", discountedPrice));
    }

    /** The course as returned by each API that shows course cards. */
    private Map<String, Map<String, Object>> cards() throws Exception {
        String category = transaction.execute(
                _ -> entityManager.find(Course.class, courseId).getCategory().getName());
        Map<String, Map<String, Object>> cards = new LinkedHashMap<>();
        cards.put(
                "search",
                card(get("/api/v1/courses/search").param("categoryName", category), "$.data.content[?(@.id == %d)]"));
        cards.put("category", card(get("/api/v1/courses/category/{name}", category), "$.data[?(@.id == %d)]"));
        cards.put("best sellers", card(get("/api/v1/orders/beseller-courses"), "$.data[?(@.id == %d)]"));
        cards.put(
                "cart", card(get("/api/v1/carts").with(as(cartOwner(), "STUDENT")), "$.data[*].course[?(@.id == %d)]"));
        cards.put(
                "my courses",
                card(
                        get("/api/v1/learning-course/student").with(as(student, "STUDENT")),
                        "$.data[*].course[?(@.id == %d)]"));
        return cards;
    }

    /** Not enrolled, because an owned course cannot be put in the cart. */
    private String cartOwner() {
        return "cart-" + student;
    }

    private Map<String, Object> card(MockHttpServletRequestBuilder request, String path) throws Exception {
        List<Map<String, Object>> found = JsonPath.read(body(mockMvc.perform(request)), path.formatted(courseId));
        assertThat(found).hasSize(1);
        return found.getFirst();
    }

    private Map<String, Object> details() throws Exception {
        return JsonPath.read(body(mockMvc.perform(get("/api/v1/courses/{id}", courseId))), "$.data");
    }
}
