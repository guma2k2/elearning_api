package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.ELevel;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.order.model.Cart;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Filters, paging, order, ratings and the number of queries of the course lists. */
class CourseListTest extends CourseApiTest {

    private static final String SEARCH = "/api/v1/courses/search";
    private static final String BY_CATEGORY = "/api/v1/courses/category/{name}";
    private static final String STAFF_LIST = "/api/v1/admin/courses/paging";
    private static final String BEST_SELLERS = "/api/v1/orders/beseller-courses";
    private static final String CARTS = "/api/v1/carts";
    private static final String MY_COURSES = "/api/v1/learning-course/student";
    private static final RequestPostProcessor ADMIN = as("admin", "ADMIN");
    private static final int MAX_SEARCH_STATEMENTS = 7;

    /** Holds only the courses of the running test, because all tests share one database. */
    private String category;

    @BeforeEach
    void findCategory() {
        category = transaction.execute(
                _ -> entityManager.find(Course.class, courseId).getCategory().getName());
    }

    // --- Filters

    @Test
    void levelFilterReturnsCoursesWithAnyOfTheLevels() throws Exception {
        Long expert = saveCourse("Expert", course -> course.setLevel(ELevel.Expert));
        Long intermediate = saveCourse("Intermediate", course -> course.setLevel(ELevel.Intermediate));

        expectIds(search().param("level", "Beginner"), courseId);
        expectIds(search().param("level", "Beginner", "Expert"), courseId, expert);
        expectIds(search().param("level", "Beginner,Expert"), courseId, expert);
        expectIds(search().param("level", "AllLevel"));
        for (String[] empty : List.of(new String[] {""}, new String[] {"", ""})) {
            expectIds(search().param("level", empty), courseId, expert, intermediate);
            expectIds(search().param("free", empty), courseId, expert, intermediate);
        }
        expectIds(search(), courseId, expert, intermediate);
    }

    @Test
    void unknownEnumValueNamesTheParameter() throws Exception {
        for (MockHttpServletRequestBuilder request : List.of(
                search().param("level", "abc"),
                search().param("level", "Beginner", "abc"),
                get(STAFF_LIST).param("status", "abc").with(ADMIN))) {
            expectError(mockMvc.perform(request), "400", ErrorCode.INVALID_ENUM_VALUE);
        }
        mockMvc.perform(search().param("level", "Beginner", "abc"))
                .andExpect(jsonPath("$.message")
                        .value("Invalid value 'abc' for field 'level'."
                                + " Allowed values: Beginner, Intermediate, Expert, AllLevel"));
    }

    @Test
    void filtersCanBeCombined() throws Exception {
        String keyword = "Kotlin " + UUID.randomUUID().toString().substring(0, 8);
        Long match = saveCourse(keyword + " A", course -> course.setFree(true));
        Long secondMatch = saveCourse(keyword + " B", course -> course.setFree(true));
        Long paid = saveCourse(keyword + " C", _ -> {});
        Long otherLevel = saveCourse(keyword + " D", course -> {
            course.setFree(true);
            course.setLevel(ELevel.Expert);
        });
        Long badRating = saveCourse(keyword + " E", course -> course.setFree(true));
        Long otherTitle = saveCourse("Other", course -> course.setFree(true));
        List.of(match, secondMatch, paid, otherLevel, otherTitle)
                .forEach(id -> saveReview(id, 4, ReviewStatus.PUBLISHED));
        saveReview(badRating, 3, ReviewStatus.PUBLISHED);

        mockMvc.perform(search().param("keyword", keyword.toLowerCase())
                        .param("level", "Beginner", "Intermediate")
                        .param("free", "true")
                        .param("ratingStar", "4")
                        .param("pageSize", "1"))
                .andExpect(jsonPath("$.data.total_elements").value(2))
                .andExpect(jsonPath("$.data.total_pages").value(2))
                .andExpect(jsonPath("$.data.content..id").value(contains(secondMatch.intValue())));
    }

    // --- Paging and order

    @ParameterizedTest
    @CsvSource({"pageSize,0", "pageSize,51", "pageSize,-1", "pageSize,abc", "pageNum,-1", "pageNum,abc"})
    void invalidPageIsRefused(String parameter, String value) throws Exception {
        for (MockHttpServletRequestBuilder request : pagedLists()) {
            expectError(mockMvc.perform(request.param(parameter, value)), "400", ErrorCode.BAD_REQUEST);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "50"})
    void smallestAndLargestPageSizeWork(String pageSize) throws Exception {
        for (MockHttpServletRequestBuilder request : pagedLists()) {
            mockMvc.perform(request.param("pageSize", pageSize))
                    .andExpect(jsonPath("$.status").value("200"));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void staffListShowsTheLastUpdatedCourseFirst(boolean editedSinceReview) throws Exception {
        Long oldest = saveEditedCourse("Oldest", "2026-01-01");
        Long newest = saveEditedCourse("Newest", "2026-01-03");
        Long sameTime = saveEditedCourse("Same time", "2026-01-02");
        Long sameTimeLater = saveEditedCourse("Same time later", "2026-01-02");
        setUpdatedAt(courseId, "2025-01-01");

        List<Integer> ids = new ArrayList<>();
        for (int page = 0; page < 4; page++) {
            String response = mockMvc.perform(get(STAFF_LIST)
                            .param("pageNum", String.valueOf(page))
                            .param("pageSize", "1")
                            .param("editedSinceReview", String.valueOf(editedSinceReview))
                            .with(as(owner, "INSTRUCTOR")))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            ids.addAll(JsonPath.read(response, "$.data.content[*].id"));
        }

        assertThat(ids)
                .containsExactly(newest.intValue(), sameTimeLater.intValue(), sameTime.intValue(), oldest.intValue());
    }

    // --- Ratings

    @Test
    void everyCourseCardAndDetailShowsTheRatingOfApprovedReviews() throws Exception {
        saveReview(courseId, 4, ReviewStatus.PUBLISHED);
        saveReview(courseId, 5, ReviewStatus.PUBLISHED);
        saveReview(courseId, 1, ReviewStatus.UNDER_REVIEW);
        saveReview(courseId, 1, ReviewStatus.UNPUBLISHED);
        addToCart(courseId);
        sell(courseId, 1);
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");

        expectRating(search(), "$.data.content[0]", 4.5, 2);
        expectRating(get(BY_CATEGORY, category), "$.data[0]", 4.5, 2);
        expectRating(get(CARTS).with(student), "$.data[0].course", 4.5, 2);
        expectRating(get(MY_COURSES).with(student), "$.data[0].course", 4.5, 2);
        expectRating(get("/api/v1/courses/{id}", courseId), "$.data", 4.5, 2);
        expectRating(get("/api/v1/admin/courses/{id}", courseId).with(ADMIN), "$.data", 4.5, 2);
        mockMvc.perform(get(BEST_SELLERS))
                .andExpect(jsonPath("$.data[?(@.id == %d)].average_rating".formatted(courseId))
                        .value(contains(4.5)))
                .andExpect(jsonPath("$.data[?(@.id == %d)].rating_count".formatted(courseId))
                        .value(contains(2)));

        expectIds(search().param("ratingStar", "4.5"), courseId);
        expectIds(search().param("ratingStar", "5"));
    }

    @Test
    void courseWithoutApprovedReviewsHasNoRating() throws Exception {
        saveReview(courseId, 5, ReviewStatus.UNDER_REVIEW);

        expectRating(search(), "$.data.content[0]", 0, 0);
        expectIds(search().param("ratingStar", "1"));
        expectIds(search().param("ratingStar", "0"), courseId);
    }

    /** 4.3 is not exact in binary, and 4.25 and 4.35 are halfway between two shown ratings. */
    @ParameterizedTest
    @CsvSource({"2,1,4.3,4.4", "3,1,4.3,4.4", "13,7,4.4,4.5"})
    void ratingFilterComparesWithTheShownRating(int fours, int fives, String shown, String higher) throws Exception {
        saveReviews(courseId, fours, 4);
        saveReviews(courseId, fives, 5);

        expectRating(search(), "$.data.content[0]", Double.parseDouble(shown), fours + fives);
        expectIds(search().param("ratingStar", shown), courseId);
        expectIds(search().param("ratingStar", higher));
    }

    // --- Content of the cards and number of queries

    @Test
    void cardsKeepTheItemTotalAndDuration() throws Exception {
        Long empty = saveCourse("Empty", _ -> {});
        Long large = saveCourse("Large", _ -> {});
        addSections(large, 2, 1800);

        mockMvc.perform(search())
                .andExpect(jsonPath("$.data.content[*].id")
                        .value(contains(large.intValue(), empty.intValue(), courseId.intValue())))
                .andExpect(jsonPath("$.data.content[*].total_lectures").value(contains(4, 0, 2)))
                .andExpect(jsonPath("$.data.content[*].total_duration_course")
                        .value(contains("1 giờ 0 phút", "0 phút 0 giây", "2 phút 5 giây")))
                .andExpect(jsonPath("$.data.content[*].created_by")
                        .value(contains("In Structor", "In Structor", "In Structor")));
    }

    @Test
    void numberOfQueriesDoesNotGrowWithTheCourses() throws Exception {
        addToCart(courseId);
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");
        // Not a full page, because Spring Data counts the rows only then.
        List<MockHttpServletRequestBuilder> requests = List.of(
                search().param("pageSize", "50"),
                get(BY_CATEGORY, category),
                get(CARTS).with(student));
        List<Long> withOneCourse = countStatements(requests);

        for (int i = 0; i < 9; i++) {
            Long id = saveCourseOfAnotherInstructor("Many " + i);
            addSections(id, 10, 60);
            saveReview(id, 5, ReviewStatus.PUBLISHED);
            addToCart(id);
            sell(id, 1);
        }

        assertThat(countStatements(requests)).isEqualTo(withOneCourse);
        // A full page also counts the rows.
        assertThat(countStatements(List.of(search().param("pageSize", "10"), get(BEST_SELLERS))))
                .allSatisfy(statements -> assertThat(statements).isBetween(1L, (long) MAX_SEARCH_STATEMENTS));
    }

    @Test
    void onlySalesCountForTheBestSellers() throws Exception {
        Long unpaid = saveCourse("Unpaid", _ -> {});
        Long refunded = saveCourse("Refunded", _ -> {});
        saveOrderOf(unpaid, 500, EOrderStatus.FAILURE, false);
        saveOrderOf(unpaid, 500, EOrderStatus.PENDING, false);
        saveOrderOf(refunded, 500, EOrderStatus.SUCCESS, true);
        // Fewer than in the test of the order, which shares the database.
        sell(courseId, 100);

        mockMvc.perform(get(BEST_SELLERS))
                .andExpect(jsonPath("$.data[*].id", hasItem(courseId.intValue())))
                .andExpect(jsonPath("$.data[*].id", not(hasItem(unpaid.intValue()))))
                .andExpect(jsonPath("$.data[*].id", not(hasItem(refunded.intValue()))));
    }

    @Test
    void bestSellersKeepTheirOrder() throws Exception {
        Long second = saveCourse("Second", _ -> {});
        Long first = saveCourse("First", _ -> {});
        sell(second, 200);
        sell(first, 201);

        mockMvc.perform(get(BEST_SELLERS))
                .andExpect(jsonPath("$.data[0].id").value(first.intValue()))
                .andExpect(jsonPath("$.data[1].id").value(second.intValue()));
    }

    // --- Helpers

    private MockHttpServletRequestBuilder search() {
        return get(SEARCH).param("categoryName", category);
    }

    private List<MockHttpServletRequestBuilder> pagedLists() {
        return List.of(
                get(SEARCH),
                get(BY_CATEGORY, category),
                get(STAFF_LIST).with(as(owner, "INSTRUCTOR")),
                get("/api/v1/reviews/search/{id}", courseId));
    }

    private void expectIds(MockHttpServletRequestBuilder request, Long... ids) throws Exception {
        ResultActions result = mockMvc.perform(request)
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.total_elements").value(ids.length));
        if (ids.length > 0) {
            result.andExpect(jsonPath("$.data.content[*].id")
                    .value(containsInAnyOrder(
                            List.of(ids).stream().map(Long::intValue).toArray())));
        }
    }

    private void expectRating(MockHttpServletRequestBuilder request, String course, double average, int count)
            throws Exception {
        mockMvc.perform(request)
                .andExpect(jsonPath(course + ".id").value(courseId.intValue()))
                .andExpect(jsonPath(course + ".average_rating").value(average))
                .andExpect(jsonPath(course + ".rating_count").value(count));
    }

    private List<Long> countStatements(List<MockHttpServletRequestBuilder> requests) throws Exception {
        Statistics statistics = entityManager
                .getEntityManagerFactory()
                .unwrap(SessionFactory.class)
                .getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            List<Long> counts = new ArrayList<>();
            for (MockHttpServletRequestBuilder request : requests) {
                statistics.clear();
                mockMvc.perform(request).andExpect(jsonPath("$.status").value("200"));
                counts.add(statistics.getPrepareStatementCount());
            }
            return counts;
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    private Long saveCourse(String title, Consumer<Course> change) {
        return transaction.execute(_ -> {
            User instructor = entityManager.find(Course.class, courseId).getUser();
            return persistCourse(title, instructor, change);
        });
    }

    private Long saveCourseOfAnotherInstructor(String title) {
        return transaction.execute(_ -> {
            User instructor = User.builder()
                    .email(UUID.randomUUID().toString())
                    .firstName("An")
                    .lastName("Other")
                    .active(true)
                    .role(ERole.ROLE_INSTRUCTOR)
                    .build();
            entityManager.persist(instructor);
            return persistCourse(title, instructor, _ -> {});
        });
    }

    private Long persistCourse(String title, User instructor, Consumer<Course> change) {
        Category sameCategory = entityManager.find(Course.class, courseId).getCategory();
        String uniqueTitle = title + " " + UUID.randomUUID().toString().substring(0, 8);
        Course course = Course.builder()
                .title(uniqueTitle)
                .slug(uniqueTitle)
                .price(100_000L)
                .level(ELevel.Beginner)
                .status(CourseStatus.PUBLISHED)
                .user(instructor)
                .category(sameCategory)
                .build();
        change.accept(course);
        entityManager.persist(course);
        return course.getId();
    }

    private Long saveEditedCourse(String title, String updatedAt) {
        Long id = saveCourse(title, _ -> {});
        setUpdatedAt(id, updatedAt);
        return id;
    }

    private void setUpdatedAt(Long id, String date) {
        transaction.executeWithoutResult(_ -> entityManager
                .createNativeQuery(
                        "update course set updated_at = cast(:date as timestamp), content_updated_at = now() where id = :id")
                .setParameter("date", date)
                .setParameter("id", id)
                .executeUpdate());
    }

    /** Each section has one lecture and one quiz. */
    private void addSections(Long id, int sections, int secondsPerLecture) {
        transaction.executeWithoutResult(_ -> {
            Course course = entityManager.find(Course.class, id);
            for (int i = 0; i < sections; i++) {
                Section section = Section.builder()
                        .title("Section " + i)
                        .number(i)
                        .course(course)
                        .build();
                entityManager.persist(section);
                entityManager.persist(Lecture.builder()
                        .title("Lecture " + i)
                        .duration(secondsPerLecture)
                        .section(section)
                        .build());
                entityManager.persist(
                        Quiz.builder().title("Quiz " + i).section(section).build());
            }
        });
    }

    private void saveReviews(Long id, int count, int stars) {
        for (int i = 0; i < count; i++) {
            saveReview(id, stars, ReviewStatus.PUBLISHED);
        }
    }

    private void saveReview(Long id, int stars, ReviewStatus status) {
        transaction.executeWithoutResult(_ -> entityManager.persist(Review.builder()
                .course(entityManager.getReference(Course.class, id))
                .student(findStudent(otherStudent))
                .ratingStar(stars)
                .status(status)
                .build()));
    }

    private void addToCart(Long id) {
        transaction.executeWithoutResult(_ -> entityManager.persist(Cart.builder()
                .course(entityManager.getReference(Course.class, id))
                .student(findStudent(enrolledStudent))
                .build()));
    }
}
