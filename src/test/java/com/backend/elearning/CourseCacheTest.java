package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Checks that a cached list does not keep a course that was taken down. */
@Import(CourseCacheTest.CacheTestConfig.class)
class CourseCacheTest extends CourseApiTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class CacheTestConfig {

        @Bean
        RecordingCacheManager cacheManager() {
            return new RecordingCacheManager();
        }
    }

    /** Records whether a transaction was still open when a cache was cleared. */
    static class RecordingCacheManager extends ConcurrentMapCacheManager {

        private final List<Boolean> clearedInTransaction = new CopyOnWriteArrayList<>();

        @Override
        protected Cache createConcurrentMapCache(String name) {
            return new ConcurrentMapCache(name, new ConcurrentHashMap<>(), true) {
                @Override
                public void clear() {
                    clearedInTransaction.add(TransactionSynchronizationManager.isActualTransactionActive());
                    super.clear();
                }
            };
        }
    }

    @Autowired
    private RecordingCacheManager cacheManager;

    @Test
    void takenDownCourseLeavesTheCachedListsAfterTheCommit() throws Exception {
        String category = transaction.execute(
                _ -> entityManager.find(Course.class, courseId).getCategory().getName());
        expectListed(category, 1);
        // Shows that the second result comes from the cache.
        updateCourse(course -> course.setStatus(null));
        expectListed(category, 1);
        updateCourse(course -> course.setStatus(CourseStatus.PUBLISHED));

        mockMvc.perform(put("/api/v1/admin/courses/{id}/status", courseId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"UNPUBLISHED\", \"reason\": \"Reason\"}")
                        .with(as(otherInstructor, "ADMIN")))
                .andExpect(jsonPath("$.status").value("204"));

        expectListed(category, 0);
        assertThat(cacheManager.clearedInTransaction).isNotEmpty().containsOnly(false);
    }

    @Test
    void hidingAndPublishingACategoryShowsAtOnceInTheCachedLists() throws Exception {
        Category category = transaction.execute(_ -> {
            Category saved = entityManager.find(Course.class, courseId).getCategory();
            Hibernate.initialize(saved);
            return saved;
        });
        String path = "$.data[?(@.id == %d)]".formatted(category.getId());
        mockMvc.perform(get("/api/v1/category/parents"))
                .andExpect(jsonPath(path).isNotEmpty());
        mockMvc.perform(get("/api/v1/category/name/{name}", category.getName()))
                .andExpect(jsonPath("$.data.id").value(category.getId()));
        cacheManager.clearedInTransaction.clear();

        publish(category, false);

        mockMvc.perform(get("/api/v1/category/parents"))
                .andExpect(jsonPath(path).isEmpty());
        expectError(
                mockMvc.perform(get("/api/v1/category/name/{name}", category.getName())),
                "400",
                ErrorCode.CATEGORY_NOT_FOUND);
        publish(category, true);
        mockMvc.perform(get("/api/v1/category/parents"))
                .andExpect(jsonPath(path).isNotEmpty());
        assertThat(cacheManager.clearedInTransaction).isNotEmpty().containsOnly(false);
    }

    private void publish(Category category, boolean published) throws Exception {
        mockMvc.perform(put("/api/v1/admin/category/{id}", category.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"%s\", \"is_publish\": %s}".formatted(category.getName(), published))
                        .with(as("admin", "ADMIN")))
                .andExpect(jsonPath("$.status").value("204"));
    }

    private void expectListed(String category, int courses) throws Exception {
        mockMvc.perform(get("/api/v1/courses/search").param("categoryName", category))
                .andExpect(jsonPath("$.data.total_elements").value(courses));
        mockMvc.perform(get("/api/v1/courses/category/{name}", category))
                .andExpect(jsonPath("$.data.length()").value(courses));
    }
}
