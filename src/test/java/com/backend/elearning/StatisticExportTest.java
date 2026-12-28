package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** The Excel files show the numbers of the view APIs (spec 016, B5). */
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
                expected.add(List.of("Stt", "Thời gian", "Tổng tiền (đồng)"));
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
            expected.add(List.of("Stt", "Tên khóa học", "Số lượng", "Tổng tiền (đồng)"));
            for (Map<String, Object> course : courses(WHOLE_YEAR, caller)) {
                expected.add(
                        List.of(expected.size(), course.get("course"), course.get("quantity"), course.get("price")));
            }

            assertThat(expected).hasSize(caller == admin ? 3 : 2);
            assertThat(rows(COURSE + EXPORT + WHOLE_YEAR, caller)).isEqualTo(expected);
        }
    }

    private List<List<Object>> rows(String path, RequestPostProcessor caller) throws Exception {
        MockHttpServletResponse response =
                mockMvc.perform(get(path).with(caller)).andReturn().getResponse();
        assertThat(response.getHeader("Content-Disposition")).isEqualTo("attachment; filename=statistics.xlsx");
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            List<List<Object>> rows = new ArrayList<>();
            for (Row row : workbook.getSheetAt(0)) {
                List<Object> cells = new ArrayList<>();
                row.forEach(cell -> cells.add(
                        cell.getCellType() == CellType.NUMERIC
                                ? (Object) (int) cell.getNumericCellValue()
                                : cell.getStringCellValue()));
                rows.add(cells);
            }
            return rows;
        }
    }
}
