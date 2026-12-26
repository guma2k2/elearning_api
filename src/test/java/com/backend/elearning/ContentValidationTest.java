package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.jayway.jsonpath.JsonPath;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

/** Checks that all the data sent is saved, and that invalid data is refused before it reaches the database. */
class ContentValidationTest extends CourseApiTest {

    private static final String ADMIN = "/api/v1/admin/";
    private static final String ANSWERS = "answers";

    @Autowired
    private ObjectMapper objectMapper;

    private Map<String, Map<String, Object>> validBodies;
    private Map<String, Long> ids;

    @BeforeEach
    void prepareBodies() {
        Integer categoryId = entityManager
                .createQuery("select c.category.id from Course c where c.id = :id", Integer.class)
                .setParameter("id", courseId)
                .getSingleResult();
        ids = Map.of(
                "courses", courseId,
                "sections", sectionId,
                "lectures", lectureId,
                "quizzes", quizId,
                "questions", questionId);
        Map<String, Object> answer = new HashMap<>(Map.of("answer_text", "Yes", "reason", "Because", "correct", true));
        answer.put("id", answerId());
        validBodies = Map.of(
                "courses",
                        Map.of(
                                "title",
                                "Title " + UUID.randomUUID().toString().substring(0, 8),
                                "free",
                                false,
                                "price",
                                100,
                                "category_id",
                                categoryId),
                "sections", Map.of("title", "Section", "number", 1, "course_id", courseId),
                "lectures",
                        Map.of(
                                "title",
                                "Lecture",
                                "number",
                                1,
                                "duration",
                                60,
                                "video",
                                "video",
                                "section_id",
                                sectionId),
                "quizzes", Map.of("title", "Quiz", "number", 1, "section_id", sectionId),
                "questions",
                        Map.of(
                                "title",
                                "Question",
                                "type",
                                "SINGLE_CHOICE",
                                "quiz_id",
                                quizId,
                                ANSWERS,
                                List.of(answer)));
    }

    static Stream<Arguments> limits() {
        return Stream.of(
                Arguments.of("courses", "headline", 255),
                Arguments.of("courses", "image", 255),
                Arguments.of("courses", "objectives", 255),
                Arguments.of("courses", "requirements", 255),
                Arguments.of("courses", "target_audiences", 255),
                Arguments.of("sections", "title", 255),
                Arguments.of("sections", "objective", 255),
                Arguments.of("lectures", "title", 80),
                Arguments.of("lectures", "lecture_details", 20_000),
                Arguments.of("lectures", "video", 255),
                Arguments.of("quizzes", "title", 255),
                Arguments.of("quizzes", "description", 2_000),
                Arguments.of("questions", "title", 2_000),
                Arguments.of("questions", "answer_text", 2_000),
                Arguments.of("questions", "reason", 2_000));
    }

    @ParameterizedTest
    @MethodSource("limits")
    void textIsSavedUpToItsLimit(String resource, String field, int limit) throws Exception {
        String longest = "ế".repeat(limit);
        expectBadRequest(resource, field, longest + "x");

        for (Long id : savedIds(resource, field, longest)) {
            staffContent(resource, id)
                    .andExpect(jsonPath("$..['%s']".formatted(savedName(field)), hasItem(valueOf(field, longest))));
        }
    }

    /** Creates and updates, and returns both ids. */
    private List<Long> savedIds(String resource, String field, String value) throws Exception {
        String created = send(post(ADMIN + resource), bodyWith(resource, field, valueOf(field, value), true))
                .andExpect(jsonPath("$.status").value("200"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        // The created course has the title already.
        Map<String, Object> update = resource.equals("courses")
                ? with(bodyWith(resource, field, valueOf(field, value), false), "title", "Updated " + courseId)
                : bodyWith(resource, field, valueOf(field, value), false);
        send(put(ADMIN + resource + "/{id}", ids.get(resource)), update)
                .andExpect(jsonPath("$.status").value("200"));
        return List.of(JsonPath.<Number>read(created, "$.data.id").longValue(), ids.get(resource));
    }

    /** Lectures and quizzes have no API of their own to read them. */
    private ResultActions staffContent(String resource, Long id) throws Exception {
        String path = switch (resource) {
            case "lectures", "quizzes" -> "sections/" + sectionId;
            default -> resource + "/" + id;
        };
        return mockMvc.perform(get(ADMIN + path).with(as(owner, "INSTRUCTOR")))
                .andExpect(jsonPath("$.status").value("200"));
    }

    static Stream<Arguments> invalidValues() {
        return Stream.of(
                        Stream.of("sections", "lectures", "quizzes", "questions", "courses")
                                .flatMap(resource ->
                                        Stream.of(null, "", "  ").map(blank -> Arguments.of(resource, "title", blank))),
                        Stream.of(null, "", "  ").map(blank -> Arguments.of("questions", "answer_text", blank)),
                        Stream.of(
                                Arguments.of("courses", "category_id", null),
                                Arguments.of("sections", "course_id", null),
                                Arguments.of("lectures", "section_id", null),
                                Arguments.of("quizzes", "section_id", null),
                                Arguments.of("questions", "quiz_id", null),
                                Arguments.of("questions", ANSWERS, null),
                                Arguments.of("questions", ANSWERS, Arrays.asList((Object) null)),
                                Arguments.of("lectures", "duration", -1),
                                Arguments.of("lectures", "duration", null)))
                .flatMap(stream -> stream);
    }

    @ParameterizedTest
    @MethodSource("invalidValues")
    void invalidValueIsRefused(String resource, String field, Object value) throws Exception {
        expectBadRequest(resource, field, value);
    }

    private void expectBadRequest(String resource, String field, Object value) throws Exception {
        String before = content();
        Object sent = value instanceof String text ? valueOf(field, text) : value;
        for (MockHttpServletRequestBuilder request :
                List.of(post(ADMIN + resource), put(ADMIN + resource + "/{id}", ids.get(resource)))) {
            expectError(send(request, bodyWith(resource, field, sent, false)), "400", ErrorCode.BAD_REQUEST);
        }
        assertThat(content()).isEqualTo(before);
    }

    @Test
    void lectureWithoutADurationIsRefused() throws Exception {
        Map<String, Object> body = new HashMap<>(validBodies.get("lectures"));
        body.remove("duration");

        expectError(send(post(ADMIN + "lectures"), body), "400", ErrorCode.BAD_REQUEST);
    }

    @Test
    void newCourseKeepsEverythingThatWasSent() throws Exception {
        String description = "Long description ".repeat(300).substring(0, 5_000);
        Map<String, Object> body = new HashMap<>(validBodies.get("courses"));
        body.putAll(Map.of(
                "headline",
                "Headline",
                "description",
                description,
                "objectives",
                List.of("Objective 1", "Objective 2"),
                "requirements",
                List.of("Requirement"),
                "target_audiences",
                List.of("Audience"),
                "image",
                "image.png",
                "level",
                "Expert"));

        staffContent("courses", create("courses", body))
                .andExpect(jsonPath("$.data.headline").value("Headline"))
                .andExpect(jsonPath("$.data.description").value(description))
                .andExpect(jsonPath("$.data.objectives", contains("Objective 1", "Objective 2")))
                .andExpect(jsonPath("$.data.requirements", contains("Requirement")))
                .andExpect(jsonPath("$.data.target_audiences", contains("Audience")))
                .andExpect(jsonPath("$.data.image").value("image.png"))
                .andExpect(jsonPath("$.data.level").value("Expert"))
                .andExpect(jsonPath("$.data.price").value(100));
    }

    @Test
    void optionalFieldsCanBeLeftOut() throws Exception {
        Long courseWithEmptyImage = create("courses", with(validBodies.get("courses"), "image", ""));
        staffContent("courses", courseWithEmptyImage)
                .andExpect(jsonPath("$.data.image").doesNotExist())
                .andExpect(jsonPath("$.data.level").value(""));

        create("lectures", Map.of("title", "Lecture", "number", 1, "duration", 0, "section_id", sectionId));
    }

    @Test
    void newLectureKeepsEverythingThatWasSent() throws Exception {
        Map<String, Object> body = new HashMap<>(validBodies.get("lectures"));
        body.putAll(Map.of("video", "new-video", "lecture_details", "New details", "duration", 75));

        Long id = create("lectures", body);

        String lecture = "$.data.curriculums[?(@.type == 'lecture' && @.id == %d)]".formatted(id);
        staffContent("lectures", id)
                .andExpect(jsonPath(lecture + ".video_id").value("new-video"))
                .andExpect(jsonPath(lecture + ".lecture_details").value("New details"))
                .andExpect(jsonPath(lecture + ".formatted_duration").value("01:15"));
    }

    @Test
    void unknownParentsAreReportedByTheirOwnCode() throws Exception {
        expectUnknown("courses", "category_id", ErrorCode.CATEGORY_NOT_FOUND);
        expectUnknown("sections", "course_id", ErrorCode.COURSE_NOT_FOUND);
        expectUnknown("lectures", "section_id", ErrorCode.SECTION_NOT_FOUND);
        expectUnknown("quizzes", "section_id", ErrorCode.SECTION_NOT_FOUND);
        expectUnknown("questions", "quiz_id", ErrorCode.QUIZ_NOT_FOUND);

        expectError(
                send(
                        put(ADMIN + "courses/{id}", courseId),
                        with(validBodies.get("courses"), "category_id", UNKNOWN_ID)),
                "400",
                ErrorCode.CATEGORY_NOT_FOUND);
        expectError(
                send(put(ADMIN + "quizzes/{id}", UNKNOWN_ID), validBodies.get("quizzes")),
                "400",
                ErrorCode.QUIZ_NOT_FOUND);
    }

    private void expectUnknown(String resource, String field, ErrorCode expected) throws Exception {
        expectError(send(post(ADMIN + resource), with(validBodies.get(resource), field, UNKNOWN_ID)), "400", expected);
    }

    private Long create(String resource, Map<String, Object> body) throws Exception {
        String response = send(post(ADMIN + resource), body)
                .andExpect(jsonPath("$.status").value("200"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.<Number>read(response, "$.data.id").longValue();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Map<String, Object> body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body))
                .with(as(owner, "INSTRUCTOR")));
    }

    /** Puts answer fields into the answer. A new question must not send the id of a stored answer. */
    private Map<String, Object> bodyWith(String resource, String field, Object value, boolean isNew) {
        Map<String, Object> body = validBodies.get(resource);
        if (!resource.equals("questions") || field.equals(ANSWERS)) {
            return with(body, field, value);
        }
        Map<String, Object> answer = new HashMap<>(JsonPath.<Map<String, Object>>read(body, "$.answers[0]"));
        if (isNew) {
            answer.remove("id");
        }
        if (List.of("answer_text", "reason").contains(field)) {
            answer.put(field, value);
            return with(body, ANSWERS, List.of(answer));
        }
        return with(with(body, ANSWERS, List.of(answer)), field, value);
    }

    private static Map<String, Object> with(Map<String, Object> body, String field, Object value) {
        Map<String, Object> changed = new HashMap<>(body);
        changed.put(field, value);
        return changed;
    }

    /** These three fields of a course are lists of lines. */
    private static Object valueOf(String field, String text) {
        return List.of("objectives", "requirements", "target_audiences").contains(field)
                ? List.of("Short line", text)
                : text;
    }

    private static String savedName(String field) {
        return field.equals("video") ? "video_id" : field;
    }

    private Long answerId() {
        return entityManager
                .createQuery("select a.id from Answer a where a.question.id = :id", Long.class)
                .setParameter("id", questionId)
                .getSingleResult();
    }

    private String content() {
        StringBuilder rows = new StringBuilder();
        for (String table : CONTENT_TABLES) {
            rows.append(entityManager
                    .createNativeQuery("select string_agg(t\\:\\:text, '|' order by id) from %s t".formatted(table))
                    .getSingleResult());
        }
        return rows.toString();
    }
}
