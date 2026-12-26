package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Checks that every course gets its own slug, also when courses are created at the same time. */
class CourseSlugTest extends CourseApiTest {

    private static final String COURSES = "/api/v1/admin/courses";

    private String unique;

    @BeforeEach
    void chooseUniqueWord() {
        unique = UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void sameSlugGetsANumberAndEveryLearningScreenOpens() throws Exception {
        List<String> slugs = List.of(
                slugOf(create("Spring Boot " + unique)),
                slugOf(create("Spring-Boot " + unique)),
                slugOf(create("spring boot! " + unique)));

        String base = "spring-boot-" + unique;
        assertThat(slugs).containsExactly(base, base + "-2", base + "-3");
        for (String created : slugs) {
            mockMvc.perform(get("/api/v1/courses/{slug}/learn", created).with(as(owner, "INSTRUCTOR")))
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.course.slug").value(created));
        }
    }

    @Test
    void titleWithoutLettersGetsTheDefaultSlug() throws Exception {
        // The random part is made of symbols only, so that nothing of it is left.
        String symbols =
                unique.chars().mapToObj(c -> Character.toString(0x2600 + c)).reduce("", String::concat);

        assertThat(slugOf(create("###" + symbols))).matches("course(-\\d+)?");
    }

    @Test
    void renamingKeepsTheSlug() throws Exception {
        String created = create("First " + unique);
        int id = JsonPath.read(created, "$.data.id");

        String renamed = send(put(COURSES + "/{id}", id), "Second " + unique);

        assertThat(JsonPath.<String>read(renamed, "$.data.title")).isEqualTo("Second " + unique);
        assertThat(slugOf(renamed)).isEqualTo(slugOf(created)).isEqualTo("first-" + unique);
    }

    @Test
    void databaseRefusesADuplicateSlug() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(_ -> entityManager.persist(
                        Course.builder().title("Other " + unique).slug(slug).build())))
                .hasStackTraceContaining("uk_course_slug");
    }

    @Test
    void coursesCreatedAtTheSameTimeGetDifferentSlugs() throws Exception {
        for (int i = 0; i < 10; i++) {
            String title = "Round %d %s".formatted(i, unique);

            List<String> created = sendTogether(() -> create(title), () -> create(title + "!"));

            assertThat(created)
                    .extracting(CourseSlugTest::slugOf)
                    .containsExactlyInAnyOrder(
                            "round-%d-%s".formatted(i, unique), "round-%d-%s-2".formatted(i, unique));
        }
    }

    @Test
    void sameTitleAtTheSameTimeIsGivenOnce() throws Exception {
        int id = JsonPath.read(create("Renamed " + unique), "$.data.id");
        for (int i = 0; i < 10; i++) {
            String title = "Title %d %s".formatted(i, unique);
            boolean rename = i % 2 == 0;

            List<String> responses = sendTogether(
                    () -> create(title), () -> rename ? send(put(COURSES + "/{id}", id), title) : create(title));

            assertThat(responses)
                    .extracting(response -> JsonPath.<String>read(response, "$.status"))
                    .containsExactlyInAnyOrder("200", "400");
            assertThat(responses)
                    .anySatisfy(response -> assertThat(JsonPath.<Object>read(response, "$.data"))
                            .isEqualTo(ErrorCode.COURSE_TITLE_DUPLICATED.getCode()));
        }
    }

    private static List<String> sendTogether(Callable<String> first, Callable<String> second) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> one = executor.submit(first);
            Future<String> two = executor.submit(second);
            return List.of(one.get(), two.get());
        }
    }

    private String create(String title) throws Exception {
        return send(post(COURSES), title);
    }

    private String send(MockHttpServletRequestBuilder request, String title) throws Exception {
        Integer categoryId = entityManager
                .createQuery("select c.category.id from Course c where c.id = :id", Integer.class)
                .setParameter("id", courseId)
                .getSingleResult();
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "%s", "free": true, "category_id": %d}""".formatted(title, categoryId))
                        .with(as(owner, "INSTRUCTOR")))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private static String slugOf(String response) {
        return JsonPath.read(response, "$.data.slug");
    }
}
