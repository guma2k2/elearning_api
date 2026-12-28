package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.order.model.Promotion;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Managing promotions and their courses as an admin. */
class PromotionApiTest extends PurchaseApiTest {

    private static final String ASSIGNABLE = "/api/v1/admin/courses/promotions/{id}";
    private static final LocalDateTime END = NOW.plusDays(10);

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "name | null",
                "name | \"\"",
                "name | \"  \"",
                "discount_percent | null",
                "discount_percent | 0",
                "discount_percent | 101",
                "discount_percent | 10.5",
                "start_time | null",
                "start_time | \"2027-01-01 00:00:00\"",
                "start_time | \"2027-01-01T00:00:00Z\"",
                "end_time | null",
                "end_time | \"2027-13-01T00:00:00\""
            })
    void invalidDataIsRefusedAndNothingIsSaved(String field, String value) throws Exception {
        Long promotion = createPromotion(10, NOW, END);
        long saved = count();
        String body =
                promotionJson("New", 20, NOW, END).replaceFirst("(\"" + field + "\": )(\"[^\"]*\"|\\d+)", "$1" + value);

        expectError(sendJson(post(PROMOTIONS), body), "400", ErrorCode.BAD_REQUEST);
        expectError(update(promotion, body), "400", ErrorCode.BAD_REQUEST);

        assertThat(count()).isEqualTo(saved);
        assertThat(promotion(promotion).getDiscountPercent()).isEqualTo(10);
    }

    @Test
    void nameHasAtMost255Characters() throws Exception {
        id(sendJson(post(PROMOTIONS), promotionJson("n".repeat(255), 10, NOW, END)));
        expectError(
                sendJson(post(PROMOTIONS), promotionJson("n".repeat(256), 10, NOW, END)), "400", ErrorCode.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void endMustBeAfterTheStart(int days) throws Exception {
        Long promotion = createPromotion(10, NOW, END);
        String body = promotionJson("New", 20, NOW, NOW.plusDays(days));

        expectError(sendJson(post(PROMOTIONS), body), "400", ErrorCode.PROMOTION_INVALID_DATE_RANGE);
        expectError(update(promotion, body), "400", ErrorCode.PROMOTION_INVALID_DATE_RANGE);

        assertThat(promotion(promotion).getName()).isEqualTo("Sale");
    }

    @Test
    void courseCannotJoinAnOverlappingPromotion() throws Exception {
        createPromotion(10, NOW, END, courseId);
        Long inside = createPromotion(20, NOW.plusDays(1), NOW.plusDays(2));
        Long around = createPromotion(20, NOW.minusDays(1), END.plusDays(1));
        Long lastSecond = createPromotion(20, END.minusSeconds(1), END.plusDays(1));

        for (Long promotion : List.of(inside, around, lastSecond)) {
            expectError(addToPromotion(courseId, promotion), "400", ErrorCode.PROMOTION_CONFLICT);
            assertThat(courses(promotion)).isZero();
        }
    }

    @Test
    void promotionsCanFollowEachOther() throws Exception {
        createPromotion(10, NOW, END, courseId);

        createPromotion(20, END, END.plusDays(1), courseId);
        createPromotion(20, NOW.minusDays(1), NOW, courseId);
    }

    @Test
    void newDatesCannotCauseAnOverlap() throws Exception {
        createPromotion(10, NOW, END, courseId);
        Long later = createPromotion(20, END, END.plusDays(5), courseId);

        expectError(
                update(later, promotionJson("Earlier", 30, END.minusSeconds(1), END.plusDays(5))),
                "400",
                ErrorCode.PROMOTION_CONFLICT);

        assertThat(promotion(later).getStartTime()).isEqualTo(utc(END));
        assertThat(promotion(later).getName()).isEqualTo("Sale");
        assertThat(promotion(later).getDiscountPercent()).isEqualTo(20);
    }

    @Test
    void promotionDoesNotConflictWithItselfOrWithOtherCourses() throws Exception {
        Long first = courseId;
        Long promotion = createPromotion(10, NOW, END, first);
        createPromotion(10, NOW, END, newCourse(100_000L));

        update(promotion, promotionJson("Renamed", 30, NOW.plusDays(1), END))
                .andExpect(jsonPath("$.data.name").value("Renamed"))
                .andExpect(jsonPath("$.data.discount_percent").value(30));
    }

    @Test
    void onlyAnEmptyPromotionCanBeDeleted() throws Exception {
        Long promotion = createPromotion(10, NOW, END, courseId);

        expectError(remove(promotion), "400", ErrorCode.PROMOTION_HAS_COURSES);
        mockMvc.perform(delete("/api/v1/admin/remove/course/{course}/from/promotion/{id}", courseId, promotion)
                        .with(ADMIN))
                .andExpect(jsonPath("$.status").value("204"));
        remove(promotion).andExpect(jsonPath("$.status").value("204"));

        expectError(remove(promotion), "400", ErrorCode.PROMOTION_NOT_FOUND);
    }

    @Test
    void coursesToAssignAreInThisPromotionOrInNoOverlappingOne() throws Exception {
        Long own = courseId;
        Long inOverlapping = newCourse(100_000L);
        Long inEarlier = newCourse(100_000L);
        Long free = newCourse(100_000L);
        for (LocalDateTime start : List.of(NOW.minusDays(1), NOW.plusYears(1))) {
            LocalDateTime end = start.plusDays(10);
            Long promotion = createPromotion(10, start, end, own);
            createPromotion(10, end.minusDays(1), end.plusDays(1), inOverlapping);
            createPromotion(10, start.minusDays(1), start, inEarlier);

            Map<Long, Boolean> assigned = assignable(promotion);

            assertThat(assigned)
                    .containsEntry(own, true)
                    .containsEntry(inEarlier, false)
                    .containsEntry(free, false)
                    .doesNotContainKey(inOverlapping);
        }
        expectError(mockMvc.perform(get(ASSIGNABLE, UNKNOWN_ID).with(ADMIN)), "400", ErrorCode.PROMOTION_NOT_FOUND);
    }

    @Test
    void courseInAPromotionCannotBeDeleted() throws Exception {
        execute("delete from learning_course where course_id = " + courseId);
        execute("update section set deleted_at = now() where course_id = " + courseId);
        Long promotion = createPromotion(10, NOW, END, courseId);

        expectError(removeCourse(), "400", ErrorCode.COURSE_IN_PROMOTION);
        execute("delete from course_promotion where promotion_id = " + promotion);
        // Hidden sections still belong to the course.
        execute("delete from answer where question_id = " + questionId);
        execute("delete from question where id = " + questionId);
        execute("delete from quiz where id = " + quizId);
        execute("delete from lecture where id = " + lectureId);
        execute("delete from section where id = " + sectionId);
        removeCourse().andExpect(jsonPath("$.status").value("204"));
    }

    @Test
    void newestPromotionIsFirst() throws Exception {
        Long older = createPromotion(10, NOW, END);
        Long newer = createPromotion(10, NOW, END);

        mockMvc.perform(get(PROMOTIONS + "/paging").with(ADMIN))
                .andExpect(jsonPath("$.data.content[0].id").value(newer))
                .andExpect(jsonPath("$.data.content[1].id").value(older));
    }

    @Test
    void onlyAdminsManagePromotions() throws Exception {
        Long promotion = createPromotion(10, NOW, END);
        List<MockHttpServletRequestBuilder> anonymous = requests(promotion);
        for (MockHttpServletRequestBuilder request : anonymous) {
            expectError(mockMvc.perform(request), "401", ErrorCode.UNAUTHENTICATED);
        }
        for (String role : List.of("STUDENT", "INSTRUCTOR")) {
            for (MockHttpServletRequestBuilder request : requests(promotion)) {
                expectError(mockMvc.perform(request.with(as(owner, role))), "403", ErrorCode.UNAUTHORIZED);
            }
        }
    }

    @RepeatedTest(3)
    void courseAddedToTwoOverlappingPromotionsAtOnceJoinsOne() throws Exception {
        Long first = createPromotion(10, NOW, END);
        Long second = createPromotion(20, NOW, END);

        assertThat(errorsWhenSentAtOnce(() -> addToPromotion(courseId, first), () -> addToPromotion(courseId, second)))
                .containsExactlyInAnyOrder(null, ErrorCode.PROMOTION_CONFLICT.getCode());
        assertThat(courses(first) + courses(second)).isEqualTo(1);
    }

    @RepeatedTest(3)
    void datesChangedAtOnceCannotCauseAnOverlap() throws Exception {
        Long first = createPromotion(10, NOW, END, courseId);
        Long second = createPromotion(20, END.plusDays(2), END.plusDays(4), courseId);

        // Each new date is fine on its own, but not both.
        assertThat(errorsWhenSentAtOnce(
                        () -> update(first, promotionJson("First", 10, NOW, END.plusDays(2))),
                        () -> update(second, promotionJson("Second", 20, END, END.plusDays(4)))))
                .containsExactlyInAnyOrder(null, ErrorCode.PROMOTION_CONFLICT.getCode());
    }

    private List<MockHttpServletRequestBuilder> requests(Long promotion) {
        return List.of(
                get(PROMOTIONS + "/paging"),
                post(PROMOTIONS),
                put(PROMOTIONS + "/{id}", promotion),
                delete(PROMOTIONS + "/{id}", promotion),
                get(ASSIGNABLE, promotion),
                post("/api/v1/admin/add/course/{course}/to/promotion/{id}", courseId, promotion),
                delete("/api/v1/admin/remove/course/{course}/from/promotion/{id}", courseId, promotion));
    }

    private ResultActions update(Long promotion, String body) throws Exception {
        return sendJson(put(PROMOTIONS + "/{id}", promotion), body);
    }

    private ResultActions remove(Long promotion) throws Exception {
        return mockMvc.perform(delete(PROMOTIONS + "/{id}", promotion).with(ADMIN));
    }

    private ResultActions removeCourse() throws Exception {
        return mockMvc.perform(delete("/api/v1/admin/courses/{id}", courseId).with(ADMIN));
    }

    private Map<Long, Boolean> assignable(Long promotion) throws Exception {
        List<Map<String, Object>> courses =
                JsonPath.read(body(mockMvc.perform(get(ASSIGNABLE, promotion).with(ADMIN))), "$.data");
        Map<Long, Boolean> assigned = new HashMap<>();
        courses.forEach(course -> {
            assertThat(course).containsOnlyKeys("id", "title", "assigned");
            assigned.put(((Number) course.get("id")).longValue(), (Boolean) course.get("assigned"));
        });
        return assigned;
    }

    private Promotion promotion(Long id) {
        return entityManager.find(Promotion.class, id);
    }

    private long courses(Long promotion) {
        return transaction.execute(_ -> (long) promotion(promotion).getCourses().stream()
                .map(Course::getId)
                .toList()
                .size());
    }

    private long count() {
        return entityManager
                .createQuery("select count(p) from Promotion p", Long.class)
                .getSingleResult();
    }

    private void execute(String sql) {
        transaction.executeWithoutResult(
                _ -> entityManager.createNativeQuery(sql).executeUpdate());
    }
}
