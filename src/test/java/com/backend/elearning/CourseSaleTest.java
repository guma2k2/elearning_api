package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.Payment;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks the price of a course, and that only courses on sale can be found and bought. */
class CourseSaleTest extends CourseApiTest {

    private static final String PUBLIC_COURSE = "/api/v1/courses/{id}";
    private static final String STAFF_COURSES = "/api/v1/admin/courses";
    private static final RequestPostProcessor ADMIN = as("admin", "ADMIN");

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    private String title;
    private String categoryName;
    private Integer categoryId;
    private RequestPostProcessor student;

    @BeforeEach
    void readCourse() {
        student = as(otherStudent, "STUDENT");
        transaction.executeWithoutResult(_ -> {
            Course course = entityManager.find(Course.class, courseId);
            title = course.getTitle();
            categoryName = course.getCategory().getName();
            categoryId = course.getCategory().getId();
        });
    }

    @Test
    void priceIsSavedOnCreateAndUpdate() throws Exception {
        String response = save(post(STAFF_COURSES), title + " 2", "\"free\": false, \"price\": 500000")
                .andExpect(jsonPath("$.data.price").value(500_000))
                .andExpect(jsonPath("$.data.free").value(false))
                .andExpect(jsonPath("$.data.status").value("UNPUBLISHED"))
                .andExpect(jsonPath("$.data.content_updated_at").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Long newCourse = JsonPath.<Number>read(response, "$.data.id").longValue();
        assertThat(entityManager.find(Course.class, newCourse).getPrice()).isEqualTo(500_000L);

        save(put(STAFF_COURSES + "/{id}", newCourse), title + " 2", "\"free\": true, \"price\": 500000")
                .andExpect(jsonPath("$.status").value("200"));
        assertThat(entityManager.find(Course.class, newCourse).getPrice()).isNull();

        save(post(STAFF_COURSES), title + " 3", "\"free\": true, \"price\": 500000")
                .andExpect(jsonPath("$.status").value("200"));
        assertThat(entityManager
                        .createQuery("select c from Course c where c.title = :title", Course.class)
                        .setParameter("title", title + " 3")
                        .getSingleResult()
                        .getPrice())
                .isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "-1"})
    void paidCourseNeedsAPrice(String price) throws Exception {
        String fields = "\"free\": false, \"price\": " + price;

        expectError(save(post(STAFF_COURSES), title + " 2", fields), "400", ErrorCode.BAD_REQUEST);
        expectError(save(put(STAFF_COURSES + "/{id}", courseId), title, fields), "400", ErrorCode.BAD_REQUEST);

        assertThat(course().getPrice()).isEqualTo(200_000L);
        assertThat(coursesInCategory()).isEqualTo(1);
    }

    @Test
    void titleHasOneToSixtyCharacters() throws Exception {
        for (MockHttpServletRequestBuilder request :
                List.of(post(STAFF_COURSES), put(STAFF_COURSES + "/{id}", courseId))) {
            for (String invalid : List.of("", "   ", "a".repeat(61))) {
                expectError(save(request, invalid, "\"free\": true"), "400", ErrorCode.BAD_REQUEST);
            }
        }
        save(put(STAFF_COURSES + "/{id}", courseId), title + "a".repeat(60 - title.length()), "\"free\": true")
                .andExpect(jsonPath("$.status").value("200"));
    }

    @ParameterizedTest
    @EnumSource(CourseStatus.class)
    void onlyCoursesOnSaleAreFound(CourseStatus status) throws Exception {
        boolean onSale = status == CourseStatus.PUBLISHED;
        saveOrder();
        updateCourse(course -> {
            course.setStatus(status);
            course.setReasonRefused("Old reason");
        });

        mockMvc.perform(get("/api/v1/courses/search").param("keyword", title))
                .andExpect(jsonPath("$.data.total_elements").value(onSale ? 1 : 0))
                .andExpect(jsonPath("$.data.content.length()").value(onSale ? 1 : 0));
        mockMvc.perform(get("/api/v1/courses/category/{name}", categoryName))
                .andExpect(jsonPath("$.data.length()").value(onSale ? 1 : 0));
        mockMvc.perform(get("/api/v1/courses/suggestions").param("keyword", title))
                .andExpect(jsonPath("$.data", is(onSale ? List.of(title) : List.of())));
        mockMvc.perform(get("/api/v1/orders/beseller-courses"))
                .andExpect(jsonPath(
                        "$.data[*].id", onSale ? hasItem(courseId.intValue()) : not(hasItem(courseId.intValue()))));

        for (RequestPostProcessor caller : List.of(anonymous(), student, as(owner, "INSTRUCTOR"), ADMIN)) {
            ResultActions detail = mockMvc.perform(get(PUBLIC_COURSE, courseId).with(caller));
            if (onSale) {
                expectNoReviewDetails(detail, "$.data");
            } else {
                expectError(detail, "400", ErrorCode.COURSE_NOT_FOUND);
            }
        }
        expectNoReviewDetails(
                mockMvc.perform(get("/api/v1/courses/{slug}/learn", slug).with(as(enrolledStudent, "STUDENT"))),
                "$.data.course");
    }

    private static void expectNoReviewDetails(ResultActions result, String course) throws Exception {
        result.andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath(course + ".reason").value(""))
                .andExpect(jsonPath("$..content_updated_at").doesNotExist())
                .andExpect(jsonPath("$..reviewed_at").doesNotExist());
    }

    @Test
    void searchByAnyCourseFieldIsGone() throws Exception {
        for (RequestPostProcessor caller : List.of(anonymous(), ADMIN)) {
            mockMvc.perform(get("/api/v1/courses/spec")
                            .param("course", "title:" + title)
                            .with(caller))
                    .andExpect(jsonPath("$.status").value(not("200")));
        }
    }

    @ParameterizedTest
    @EnumSource(value = CourseStatus.class, names = "PUBLISHED", mode = EnumSource.Mode.EXCLUDE)
    void courseThatIsNotOnSaleCannotBeObtained(CourseStatus status) throws Exception {
        for (boolean free : new boolean[] {true, false}) {
            updateCourse(course -> {
                course.setStatus(status);
                course.setFree(free);
            });

            expectNotFound(addToCart(student));
            expectNotFound(order(student, courseId));
            expectNotFound(join(student));
        }
        assertThat(count("Cart")).isZero();
        assertThat(count("Order")).isZero();
        assertThat(count("LearningCourse")).isZero();
    }

    private void expectNotFound(ResultActions result) throws Exception {
        expectError(result, "400", ErrorCode.COURSE_NOT_FOUND);
        result.andExpect(jsonPath("$.message").value("Course %d not found".formatted(courseId)));
    }

    @Test
    void orderWithOneCourseTakenDownIsRefusedCompletely() throws Exception {
        String buyer = otherStudent;
        RequestPostProcessor buyerLogin = as(buyer, "STUDENT");
        Long courseOnSale = courseId;
        addToCart(buyerLogin).andExpect(jsonPath("$.status").value("200"));
        createCourse();
        addToCart(buyerLogin).andExpect(jsonPath("$.status").value("200"));
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));

        expectNotFound(order(buyerLogin, courseOnSale, courseId));

        otherStudent = buyer;
        assertThat(count("Order")).isZero();
        assertThat(payments()).isZero();
        assertThat(count("Cart")).isEqualTo(2);
        Long cartId = entityManager
                .createQuery("select c.id from Cart c where c.course.id = :id", Long.class)
                .setParameter("id", courseId)
                .getSingleResult();
        mockMvc.perform(get("/api/v1/carts").with(buyerLogin))
                .andExpect(jsonPath("$.data.length()").value(2));
        mockMvc.perform(put("/api/v1/carts/{id}", cartId).with(buyerLogin))
                .andExpect(jsonPath("$.status").value("204"));
        mockMvc.perform(delete("/api/v1/carts/{id}", cartId).with(buyerLogin))
                .andExpect(jsonPath("$.status").value("204"));
        assertThat(count("Cart")).isEqualTo(1);
    }

    @Test
    void enrolledStudentGetsTheSameResultsAfterTheTakedown() throws Exception {
        updateCourse(course -> {
            course.setStatus(CourseStatus.UNPUBLISHED);
            course.setFree(true);
        });
        RequestPostProcessor enrolled = as(enrolledStudent, "STUDENT");

        expectError(addToCart(enrolled), "400", ErrorCode.COURSE_ALREADY_ENROLLED);
        expectError(order(enrolled, courseId), "400", ErrorCode.COURSE_ALREADY_ENROLLED);
        join(enrolled).andExpect(jsonPath("$.status").value("204"));
        mockMvc.perform(get("/api/v1/learning-course/student").with(enrolled))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void orderCreatedBeforeTheTakedownStillLeadsToTheCourse() throws Exception {
        order(student, courseId).andExpect(jsonPath("$.status").value("200"));
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));

        transaction.executeWithoutResult(_ -> {
            Order order = entityManager
                    .createQuery("select o from Order o where o.student.email = :email", Order.class)
                    .setParameter("email", otherStudent)
                    .getSingleResult();
            Payment payment = entityManager
                    .createQuery("select p from Payment p where p.orderId = :id", Payment.class)
                    .setParameter("id", order.getId())
                    .getSingleResult();
            payment.setStatus(EPaymentStatus.COMPLETED);
            eventPublisher.publishEvent(new PaymentCompletedEvent(order.getId(), 200_000L));
        });

        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> count("LearningCourse") == 1);
        mockMvc.perform(get("/api/v1/courses/{slug}/learn", slug).with(student))
                .andExpect(jsonPath("$.status").value("200"));
    }

    private ResultActions save(MockHttpServletRequestBuilder request, String courseTitle, String fields)
            throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\": \"%s\", \"category_id\": %d, \"image\": \"\", %s}"
                        .formatted(courseTitle, categoryId, fields))
                .with(as(owner, "INSTRUCTOR")));
    }

    private ResultActions addToCart(RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(
                post("/api/v1/carts/add-to-cart/course/{id}", courseId).with(caller));
    }

    private ResultActions join(RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(post("/api/v1/learning-course")
                .param("courseId", courseId.toString())
                .with(caller));
    }

    private ResultActions order(RequestPostProcessor caller, Long... courseIds) throws Exception {
        String details =
                Arrays.stream(courseIds).map("{\"course_id\": %d}"::formatted).collect(Collectors.joining(", "));
        return mockMvc.perform(post("/api/v1/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"order_details\": [%s]}".formatted(details))
                .with(caller));
    }

    private void saveOrder() {
        transaction.executeWithoutResult(_ -> {
            Order order = Order.builder()
                    .student(findStudent(otherStudent))
                    .status(EOrderStatus.SUCCESS)
                    .build();
            entityManager.persist(order);
            entityManager.persist(OrderDetail.builder()
                    .order(order)
                    .course(entityManager.getReference(Course.class, courseId))
                    .price(200_000L)
                    .build());
        });
    }

    private Course course() {
        return entityManager.find(Course.class, courseId);
    }

    private long coursesInCategory() {
        return entityManager
                .createQuery("select count(c) from Course c where c.category.id = :id", Long.class)
                .setParameter("id", categoryId)
                .getSingleResult();
    }

    private long count(String entity) {
        return entityManager
                .createQuery("select count(e) from %s e where e.student.email = :email".formatted(entity), Long.class)
                .setParameter("email", otherStudent)
                .getSingleResult();
    }

    private long payments() {
        return entityManager
                .createQuery(
                        "select count(p) from Payment p join Student s on s.id = p.studentId where s.email = :email",
                        Long.class)
                .setParameter("email", otherStudent)
                .getSingleResult();
    }
}
