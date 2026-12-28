package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** Categories have two levels, and only admins see the hidden ones (spec 018, part B). */
class CategoryManagementTest extends CourseApiTest {

    private static final String ADMIN_CATEGORY = "/api/v1/admin/category";
    private static final JsonMapper JSON = new JsonMapper();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String suffix;

    /** On level 1, with one child. */
    private Integer parent;

    private Integer child;

    @BeforeEach
    void saveCategories() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        parent = save("Parent " + suffix, true, null);
        child = save("Child " + suffix, true, parent);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  ", "41"})
    void anInvalidNameIsRefused(@Nullable String name) throws Exception {
        expectRefused(body("41".equals(name) ? "a".repeat(41) : name, null), ErrorCode.BAD_REQUEST);
    }

    @Test
    void aDescriptionOf256CharactersIsRefused() throws Exception {
        Map<String, Object> body = body("New " + suffix, null);
        body.put("description", "a".repeat(256));
        expectRefused(body, ErrorCode.BAD_REQUEST);
    }

    @Test
    void theLongestValuesAreSavedWithoutSurroundingSpaces() throws Exception {
        String longest = suffix + "a".repeat(32);
        Map<String, Object> body = body("  " + longest + "  ", null);
        body.put("description", "a".repeat(255));

        create(body)
                .andExpect(jsonPath("$.data.name").value(longest))
                .andExpect(jsonPath("$.data.description").value("a".repeat(255)));
        String renamed = "x" + longest.substring(1);
        body.put("name", " " + renamed);
        update(parent, body).andExpect(jsonPath("$.status").value("204"));
        assertThat(row(parent)).containsEntry("name", renamed);
    }

    @Test
    void namesAreUniqueIgnoringCase() throws Exception {
        save("Âm nhạc " + suffix, true, null);

        for (String taken : List.of("Âm nhạc " + suffix, "âm NHẠC " + suffix, " Âm nhạc " + suffix + " ")) {
            expectRefused(body(taken, null), ErrorCode.CATEGORY_NAME_DUPLICATED);
        }
        create(body("Am nhac " + suffix, null)).andExpect(jsonPath("$.status").value("200"));
        // The own name does not count as taken.
        update(parent, body("PARENT " + suffix, null))
                .andExpect(jsonPath("$.status").value("204"));
    }

    @Test
    void anOldDuplicateCanStillBeHidden() throws Exception {
        Integer duplicate = save("PARENT " + suffix, true, null);
        Map<String, Object> body = body("PARENT " + suffix, null);
        body.put("is_publish", false);

        update(duplicate, body).andExpect(jsonPath("$.status").value("204"));

        assertThat(row(duplicate)).containsEntry("publish", false);
    }

    @Test
    void aThirdLevelIsRefused() throws Exception {
        Integer other = save("Other " + suffix, true, null);

        long before = countCategories();
        expectError(create(body("New " + suffix, child)), "400", ErrorCode.CATEGORY_TOO_DEEP);
        assertThat(countCategories()).isEqualTo(before);
        expectUpdateRefused(other, body("Other " + suffix, child), ErrorCode.CATEGORY_TOO_DEEP);
        expectUpdateRefused(parent, body("Parent " + suffix, other), ErrorCode.CATEGORY_TOO_DEEP);
        update(child, body("Child " + suffix, other))
                .andExpect(jsonPath("$.status").value("204"));
        assertThat(row(child)).containsEntry("parent_id", other);
    }

    @Test
    void errorsAreTranslated() throws Exception {
        asAdmin(json(post(ADMIN_CATEGORY), body("New " + suffix, child)).header(HttpHeaders.ACCEPT_LANGUAGE, "vi"))
                .andExpect(jsonPath("$.data").value(ErrorCode.CATEGORY_TOO_DEEP.getCode()))
                .andExpect(jsonPath("$.message").value("Danh mục chỉ có tối đa 2 cấp"));
        asAdmin(json(post(ADMIN_CATEGORY), body(" ", null)).header(HttpHeaders.ACCEPT_LANGUAGE, "vi"))
                .andExpect(jsonPath("$.data").value(ErrorCode.BAD_REQUEST.getCode()))
                .andExpect(jsonPath("$.message").value(containsString("không được để trống")));
    }

    @Test
    void aCategoryCannotBeBelowItself() throws Exception {
        for (Integer newParent : List.of(parent, child)) {
            expectUpdateRefused(
                    parent, body("Parent " + suffix, newParent), ErrorCode.PARENT_CATEGORY_CANNOT_BE_ITSELF);
        }
    }

    @Test
    void anUnknownParentIsRefused() throws Exception {
        expectError(create(body("New " + suffix, (int) UNKNOWN_ID)), "400", ErrorCode.CATEGORY_NOT_FOUND);
        expectUpdateRefused(child, body("Child " + suffix, (int) UNKNOWN_ID), ErrorCode.PARENT_CATEGORY_NOT_FOUND);
    }

    @Test
    void anExistingThirdLevelCanBeRenamedAndMovedUp() throws Exception {
        Integer third = save("Third " + suffix, true, child);

        update(third, body("Renamed " + suffix, child))
                .andExpect(jsonPath("$.status").value("204"));
        assertThat(row(third)).containsEntry("name", "Renamed " + suffix).containsEntry("parent_id", child);
        update(third, body("Renamed " + suffix, parent))
                .andExpect(jsonPath("$.status").value("204"));
        assertThat(row(third)).containsEntry("parent_id", parent);
    }

    @Test
    void aCategoryWithChildrenOrCoursesIsKept() throws Exception {
        Integer withCourse = categoryOfTheCourse();

        expectError(remove(parent), "400", ErrorCode.CATEGORY_HAS_CHILDREN);
        expectError(remove(withCourse), "400", ErrorCode.CATEGORY_HAS_COURSES);
        expectError(remove((int) UNKNOWN_ID), "400", ErrorCode.CATEGORY_NOT_FOUND);

        assertThat(row(child)).containsEntry("parent_id", parent);
        assertThat(categoryOfTheCourse()).isEqualTo(withCourse);
        remove(child).andExpect(jsonPath("$.status").value("204"));
        remove(parent).andExpect(jsonPath("$.status").value("204"));
    }

    @Test
    void onlyOneOfTwoRequestsAtOnceGetsTheName() throws Exception {
        String created = "Created " + suffix;
        String updated = "Updated " + suffix;

        expectError(
                sendWhileLocked(() -> rename(parent, created), () -> create(body(created, null))),
                "400",
                ErrorCode.CATEGORY_NAME_DUPLICATED);
        Integer newParent = save("New parent " + suffix, true, null);
        for (Integer parentId : new Integer[] {newParent, null}) {
            expectError(
                    sendWhileLocked(() -> rename(parent, updated), () -> update(child, body(updated, parentId))),
                    "400",
                    ErrorCode.CATEGORY_NAME_DUPLICATED);
            transaction.executeWithoutResult(_ -> rename(parent, created));
        }
    }

    @Test
    void whatIsSavedInACategoryDuringItsDeletionIsKept() throws Exception {
        ResultActions withCourse = sendWhileLocked(() -> saveCourseIn(child), () -> remove(child));
        expectError(withCourse, "400", ErrorCode.CATEGORY_HAS_COURSES);

        Integer empty = save("Empty " + suffix, true, null);
        ResultActions withChild = sendWhileLocked(
                () -> {
                    Category late = new Category("Late " + suffix);
                    late.setParent(entityManager.getReference(Category.class, empty));
                    entityManager.persist(late);
                },
                () -> remove(empty));
        expectError(withChild, "400", ErrorCode.CATEGORY_HAS_CHILDREN);
    }

    @Test
    void aCategoryCannotGetAParentThatIsBeingDeleted() throws Exception {
        Integer deleted = save("Deleted " + suffix, true, null);

        ResultActions creation = sendWhileLocked(
                () -> entityManager.remove(entityManager.find(Category.class, deleted)),
                () -> create(body("New " + suffix, deleted)));

        expectError(creation, "400", ErrorCode.CATEGORY_NOT_FOUND);
    }

    @Test
    void hiddenCategoriesAreNotPublic() throws Exception {
        Integer hiddenChild = save("Hidden child " + suffix, false, parent);
        expectVisible(parent, "Parent " + suffix, "Child " + suffix);
        expectVisible(child, "Child " + suffix);
        expectHidden(hiddenChild, "Hidden child " + suffix);

        publish(parent, false);
        expectHidden(parent, "Parent " + suffix);
        expectHidden(child, "Child " + suffix);
        assertThat(CategoryManagementTest.<List<String>>read(parents(), "$.data[*].name"))
                .doesNotContain("Parent " + suffix);
        assertThat(row(child)).containsEntry("publish", true);

        publish(parent, true);
        expectVisible(parent, "Parent " + suffix, "Child " + suffix);
        expectVisible(child, "Child " + suffix);
    }

    @Test
    void adminsSeeHiddenCategories() throws Exception {
        publish(parent, false);

        for (Integer hidden : List.of(parent, child)) {
            asAdmin(get(ADMIN_CATEGORY + "/{id}", hidden))
                    .andExpect(jsonPath("$.data.id").value(hidden));
        }
        asAdmin(get(ADMIN_CATEGORY + "/{id}", parent))
                .andExpect(jsonPath("$.data.is_publish").value(false))
                .andExpect(jsonPath("$.data.parent_id").value(-1));
        asAdmin(get(ADMIN_CATEGORY + "/paging").param("keyword", suffix))
                .andExpect(jsonPath("$.data.total_elements").value(2));
        expectError(asAdmin(get(ADMIN_CATEGORY + "/{id}", UNKNOWN_ID)), "400", ErrorCode.CATEGORY_NOT_FOUND);
    }

    @Test
    void onlyAdminsMayUseTheAdminApi() throws Exception {
        for (String role : List.of("INSTRUCTOR", "STUDENT")) {
            expectError(
                    mockMvc.perform(get(ADMIN_CATEGORY + "/{id}", parent).with(as(owner, role))),
                    "403",
                    ErrorCode.UNAUTHORIZED);
        }
        expectError(mockMvc.perform(get(ADMIN_CATEGORY + "/{id}", parent)), "401", ErrorCode.UNAUTHENTICATED);
    }

    @Test
    void theCategoryUpdatedLastIsOnTop() throws Exception {
        for (Integer updated : List.of(child, parent)) {
            String name = (String) row(updated).get("name");
            update(updated, body(name, (Integer) row(updated).get("parent_id")));
            // Without a change, the time of the update stays the same.
            jdbcTemplate.update("update category set updated_at = now() at time zone 'utc' where id = ?", updated);
            asAdmin(get(ADMIN_CATEGORY + "/paging"))
                    .andExpect(jsonPath("$.data.content[0].name").value(name));
        }
        jdbcTemplate.update("update category set updated_at = '2100-01-01' where id in (?, ?)", parent, child);
        asAdmin(get(ADMIN_CATEGORY + "/paging").param("keyword", suffix))
                .andExpect(jsonPath("$.data.content[0].id").value(child))
                .andExpect(jsonPath("$.data.content[1].id").value(parent));
        jdbcTemplate.update("update category set updated_at = created_at where id in (?, ?)", parent, child);
    }

    @Test
    void pagesHaveFrom1To50Entries() throws Exception {
        for (int pageSize : List.of(1, 50)) {
            asAdmin(get(ADMIN_CATEGORY + "/paging").param("pageSize", String.valueOf(pageSize)))
                    .andExpect(jsonPath("$.data.page_size").value(pageSize));
        }
        for (String page : List.of("pageSize=0", "pageSize=51", "pageNum=-1")) {
            expectError(asAdmin(get(ADMIN_CATEGORY + "/paging?" + page)), "400", ErrorCode.BAD_REQUEST);
        }
    }

    private void publish(Integer id, boolean published) throws Exception {
        Map<String, Object> body = body((String) row(id).get("name"), (Integer) row(id).get("parent_id"));
        body.put("is_publish", published);
        update(id, body).andExpect(jsonPath("$.status").value("204"));
    }

    private void expectVisible(Integer id, String name, String... children) throws Exception {
        mockMvc.perform(get("/api/v1/category/{id}", id))
                .andExpect(jsonPath("$.data.name").value(name));
        ResultActions byName = mockMvc.perform(get("/api/v1/category/name/{name}", name))
                .andExpect(jsonPath("$.data.id").value(id));
        assertThat(CategoryManagementTest.<List<String>>read(byName, "$.data.childrens[*].name"))
                .containsExactly(children);
        if (children.length > 0) {
            assertThat(CategoryManagementTest.<List<String>>read(
                            parents(), "$.data[?(@.id == " + id + ")].childrens[*].name"))
                    .containsExactly(children);
        }
    }

    private void expectHidden(Integer id, String name) throws Exception {
        expectError(mockMvc.perform(get("/api/v1/category/{id}", id)), "400", ErrorCode.CATEGORY_NOT_FOUND);
        expectError(mockMvc.perform(get("/api/v1/category/name/{name}", name)), "400", ErrorCode.CATEGORY_NOT_FOUND);
    }

    private ResultActions parents() throws Exception {
        return mockMvc.perform(get("/api/v1/category/parents"));
    }

    private static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    private void rename(Integer id, String name) {
        entityManager.find(Category.class, id).setName(name);
    }

    private void saveCourseIn(Integer category) {
        entityManager.persist(Course.builder()
                .title("Late " + suffix)
                .slug("late-" + suffix)
                .status(CourseStatus.UNPUBLISHED)
                .user(findStaff(owner))
                .category(entityManager.getReference(Category.class, category))
                .build());
    }

    private Integer save(String name, boolean published, @Nullable Integer parentId) {
        return transaction.execute(_ -> {
            Category category = Category.builder()
                    .name(name)
                    .publish(published)
                    .parent(parentId == null ? null : entityManager.getReference(Category.class, parentId))
                    .build();
            entityManager.persist(category);
            return category.getId();
        });
    }

    private void expectRefused(Map<String, Object> body, ErrorCode expected) throws Exception {
        long before = countCategories();
        expectError(create(body), "400", expected);
        assertThat(countCategories()).isEqualTo(before);
        expectUpdateRefused(parent, body, expected);
    }

    private void expectUpdateRefused(Integer id, Map<String, Object> body, ErrorCode expected) throws Exception {
        Map<String, Object> before = row(id);
        expectError(update(id, body), "400", expected);
        assertThat(row(id)).isEqualTo(before);
    }

    private static Map<String, Object> body(@Nullable String name, @Nullable Integer parentId) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("description", "Text");
        body.put("is_publish", true);
        body.put("parent_id", parentId);
        return body;
    }

    private ResultActions create(Map<String, Object> body) throws Exception {
        return asAdmin(json(post(ADMIN_CATEGORY), body));
    }

    private ResultActions update(Integer id, Map<String, Object> body) throws Exception {
        return asAdmin(json(put(ADMIN_CATEGORY + "/{id}", id), body));
    }

    private ResultActions remove(Integer id) throws Exception {
        return asAdmin(delete(ADMIN_CATEGORY + "/{id}", id));
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(as("admin", "ADMIN")));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Map<String, Object> body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body));
    }

    private Integer categoryOfTheCourse() {
        return jdbcTemplate.queryForObject("select category_id from course where id = ?", Integer.class, courseId);
    }

    private long countCategories() {
        return jdbcTemplate.queryForObject("select count(*) from category", Long.class);
    }

    private Map<String, Object> row(Integer id) {
        return jdbcTemplate.queryForMap("select * from category where id = ?", id);
    }
}
