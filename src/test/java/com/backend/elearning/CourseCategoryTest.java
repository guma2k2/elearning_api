package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.Course;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** A course needs a category, and no longer a topic. */
class CourseCategoryTest extends CourseApiTest {

    private Integer categoryId;
    private String categoryName;
    private String title;

    @BeforeEach
    void readCourse() {
        transaction.executeWithoutResult(_ -> {
            Course course = entityManager.find(Course.class, courseId);
            title = course.getTitle();
            categoryId = course.getCategory().getId();
            categoryName = course.getCategory().getName();
        });
    }

    @Test
    void coursesAreSavedWithoutATopicAndAnOldTopicIdIsIgnored() throws Exception {
        for (String extra : new String[] {"", ", \"topic_id\": 999999"}) {
            String body = body("\"category_id\": " + categoryId + extra);
            send(post("/api/v1/admin/courses"), body)
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.breadcrumb").value("-" + categoryName))
                    .andExpect(jsonPath("$.data.topic_id").doesNotExist())
                    .andExpect(jsonPath("$.data.total_duration_course").value(nullValue()));
            send(put("/api/v1/admin/courses/{id}", courseId), body("\"category_id\": " + categoryId + extra))
                    .andExpect(jsonPath("$.status").value("200"));
        }
    }

    @Test
    void categoryIsRequiredAndMustExist() throws Exception {
        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
            post("/api/v1/admin/courses"), put("/api/v1/admin/courses/{id}", courseId)
        }) {
            expectError(send(request, body("\"level\": \"Beginner\"")), "400", ErrorCode.BAD_REQUEST);
        }
        expectError(
                send(post("/api/v1/admin/courses"), body("\"category_id\": 999999")),
                "400",
                ErrorCode.CATEGORY_NOT_FOUND);
        expectError(
                send(put("/api/v1/admin/courses/{id}", courseId), body("\"category_id\": 999999")),
                "400",
                ErrorCode.CATEGORY_NOT_FOUND);
        assertThat(entityManager.find(Course.class, courseId).getTitle()).isEqualTo(title);
    }

    @Test
    void breadcrumbIsParentAndCategory() throws Exception {
        transaction.executeWithoutResult(_ -> {
            Category parent =
                    new Category("Parent " + UUID.randomUUID().toString().substring(0, 8));
            entityManager.persist(parent);
            entityManager.find(Category.class, categoryId).setParent(parent);
            entityManager.flush();
        });
        String parentName = entityManager
                .createQuery("select c.parent.name from Category c where c.id = :id", String.class)
                .setParameter("id", categoryId)
                .getSingleResult();

        mockMvc.perform(get("/api/v1/courses/{id}", courseId).with(anonymous()))
                .andExpect(jsonPath("$.data.breadcrumb").value(parentName + "-" + categoryName))
                .andExpect(jsonPath("$.data.topic_id").doesNotExist());
    }

    @Test
    void searchFindsTheCourseAndIgnoresAnOldTopicId() throws Exception {
        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
            get("/api/v1/courses/search").param("keyword", title),
            get("/api/v1/courses/search").param("categoryName", categoryName).param("topicId", "999999")
        }) {
            mockMvc.perform(request.with(anonymous()))
                    .andExpect(jsonPath("$.data.total_elements").value(1))
                    .andExpect(jsonPath("$.data.content[*].title").value(contains(title)));
        }
    }

    @Test
    void categoryIsDeletedOnlyWithoutCoursesAndChildren() throws Exception {
        Integer[] empty = new Integer[2];
        transaction.executeWithoutResult(_ -> {
            Category parent = new Category("P " + UUID.randomUUID().toString().substring(0, 8));
            entityManager.persist(parent);
            Category child = new Category("C " + UUID.randomUUID().toString().substring(0, 8));
            child.setParent(parent);
            entityManager.persist(child);
            empty[0] = parent.getId();
            empty[1] = child.getId();
        });

        expectError(deleteCategory(categoryId), "400", ErrorCode.CATEGORY_HAS_COURSES);
        expectError(deleteCategory(empty[0]), "400", ErrorCode.CATEGORY_HAS_CHILDREN);
        deleteCategory(empty[1]).andExpect(jsonPath("$.status").value("204"));
        deleteCategory(empty[0]).andExpect(jsonPath("$.status").value("204"));
    }

    @Test
    void topicApisAreGone() throws Exception {
        expectError(mockMvc.perform(get("/api/v1/topics/1").with(anonymous())), "401", ErrorCode.UNAUTHENTICATED);
    }

    private ResultActions deleteCategory(Integer id) throws Exception {
        return mockMvc.perform(delete("/api/v1/admin/category/{id}", id).with(as("admin", "ADMIN")));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(
                request.contentType(MediaType.APPLICATION_JSON).content(body).with(as(owner, "INSTRUCTOR")));
    }

    private static String body(String fields) {
        return """
                {"title": "New %s", "free": false, "price": 100, "image": "", %s}""".formatted(UUID.randomUUID(), fields);
    }
}
