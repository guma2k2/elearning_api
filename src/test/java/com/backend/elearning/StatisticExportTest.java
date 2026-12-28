package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.withSettings;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedConstruction;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** The Excel files show the numbers of the view APIs (spec 016, B5). */
@ExtendWith(OutputCaptureExtension.class)
class StatisticExportTest extends StatisticApiTest {

    private String instructor;

    /** One course of the instructor and one of somebody else, in one order. */
    @BeforeEach
    void sellTwoCourses() throws Exception {
        instructor = owner;
        Long own = courseId;
        Long other = newCourse(300_000L);
        pay(placeOrder(null, own, other), PAID);
    }

    @Test
    void theFileOverTimeEqualsTheView() throws Exception {
        for (RequestPostProcessor caller : List.of(admin, instructor(instructor))) {
            for (String query : List.of(YEAR, YEAR + "&month=1")) {
                List<Map<String, Object>> periods =
                        data(mockMvc.perform(get(TIME + query).with(caller)));
                List<List<Object>> expected = new ArrayList<>();
                expected.add(List.of("No.", "Period", "Total (VND)"));
                for (Map<String, Object> period : periods) {
                    expected.add(List.of(expected.size(), period.get("name"), period.get("total")));
                }

                assertThat(sum(totals(query, caller))).isPositive();
                assertThat(rows(TIME + EXPORT + query, caller)).isEqualTo(expected);
            }
        }
    }

    @Test
    void theFileByCourseEqualsTheView() throws Exception {
        for (RequestPostProcessor caller : List.of(admin, instructor(instructor))) {
            List<List<Object>> expected = new ArrayList<>();
            expected.add(List.of("No.", "Course", "Quantity", "Total (VND)"));
            for (Map<String, Object> course : courses(WHOLE_YEAR, caller)) {
                expected.add(
                        List.of(expected.size(), course.get("course"), course.get("quantity"), course.get("price")));
            }

            assertThat(expected).hasSize(caller == admin ? 3 : 2);
            assertThat(rows(COURSE + EXPORT + WHOLE_YEAR, caller)).isEqualTo(expected);
        }
    }

    /** The current language of the account counts, whatever the request asks for (spec 017, rules 40 and 41). */
    @Test
    void theTextsFollowTheLanguageOfTheAccount() throws Exception {
        RequestPostProcessor caller = request -> {
            request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "vi");
            return instructor(instructor).postProcessRequest(request);
        };
        String month = YEAR + "&month=1";
        List<List<Object>> english = rows(TIME + EXPORT + YEAR, caller);
        List<List<Object>> englishCourses = rows(COURSE + EXPORT + WHOLE_YEAR, caller);
        assertThat(english.get(1)).startsWith(1, "Month 1");
        assertThat(rows(TIME + EXPORT + month, caller).get(1)).startsWith(1, "Day 1");
        assertThat(sheetName(TIME + EXPORT + YEAR, caller)).isEqualTo("Statistics");

        jdbcTemplate.update("update \"user\" set language = 'vi' where email = ?", instructor);
        RequestPostProcessor sameCaller = request -> {
            request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "en");
            return instructor(instructor).postProcessRequest(request);
        };

        List<List<Object>> vietnamese = rows(TIME + EXPORT + YEAR, sameCaller);
        assertThat(vietnamese.getFirst()).containsExactly("Stt", "Thời gian", "Tổng tiền (đồng)");
        assertThat(vietnamese.get(1)).startsWith(1, "Th 1");
        assertThat(rows(TIME + EXPORT + month, sameCaller).get(1)).startsWith(1, "Ngày 1");
        assertThat(sheetName(TIME + EXPORT + YEAR, sameCaller)).isEqualTo("Thống kê");
        assertThat(sheetName(COURSE + EXPORT + WHOLE_YEAR, sameCaller)).isEqualTo("Thống kê");
        assertThat(names(YEAR, sameCaller)).startsWith("Th 1").endsWith("Th 12");
        assertThat(names(month, sameCaller)).startsWith("Ngày 1").endsWith("Ngày 31");
        assertThat(column(vietnamese, 2)).isEqualTo(column(english, 2));

        List<List<Object>> vietnameseCourses = rows(COURSE + EXPORT + WHOLE_YEAR, sameCaller);
        assertThat(vietnameseCourses.getFirst()).containsExactly("Stt", "Tên khóa học", "Số lượng", "Tổng tiền (đồng)");
        assertThat(vietnameseCourses.subList(1, vietnameseCourses.size()))
                .isNotEmpty()
                .isEqualTo(englishCourses.subList(1, englishCourses.size()));
    }

    /** The reason is only in the log (spec 017, rule 24). */
    @Test
    void aFailedExportDoesNotShowTheReason(CapturedOutput output) throws Exception {
        for (String path : List.of(TIME + EXPORT + YEAR, COURSE + EXPORT + WHOLE_YEAR)) {
            String reason = "No space left for " + path;
            try (MockedConstruction<XSSFWorkbook> _ = mockConstruction(
                    XSSFWorkbook.class,
                    withSettings().defaultAnswer(RETURNS_DEEP_STUBS),
                    (workbook, _) ->
                            doThrow(new IOException(reason)).when(workbook).write(any(OutputStream.class)))) {
                expectFailedExport(path, "en", "Failed to export data");
                expectFailedExport(path, "vi", "Không xuất được dữ liệu");
            }
            assertThat(output).contains("Could not write an Excel file", reason);
        }
    }

    private void expectFailedExport(String path, String language, String message) throws Exception {
        ResultActions result = mockMvc.perform(
                get(path).header(HttpHeaders.ACCEPT_LANGUAGE, language).with(admin));
        expectError(result, "400", ErrorCode.EXPORT_FAILED);
        result.andExpect(jsonPath("$.message").value(message));
    }

    private List<Object> names(String query, RequestPostProcessor caller) throws Exception {
        List<Map<String, Object>> periods =
                data(mockMvc.perform(get(TIME + query).with(caller)));
        return periods.stream().map(period -> period.get("name")).toList();
    }

    /** Without the title, which is translated. */
    private static List<Object> column(List<List<Object>> rows, int index) {
        return rows.stream().skip(1).map(row -> row.get(index)).toList();
    }

    private String sheetName(String path, RequestPostProcessor caller) throws Exception {
        byte[] file = mockMvc.perform(get(path).with(caller))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            return workbook.getSheetName(0);
        }
    }
}
