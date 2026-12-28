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
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Shared steps for the statistics (spec 016, part B). */
abstract class StatisticApiTest extends PayoutApiTest {

    protected static final String TIME = "/api/v1/statistic/time";
    protected static final String COURSE = "/api/v1/statistic/course";
    protected static final String DASHBOARD = "/api/v1/statistic/dashboard";
    protected static final String EXPORT = "/export";
    protected static final String YEAR = "?year=2027";
    protected static final String WHOLE_YEAR = "?from=2027-01-01T00:00:00&to=2027-12-31T23:59:59";

    /** Admins see the revenue of every test, and other test classes use the same database. */
    @BeforeEach
    void forgetEarlierRevenue() {
        jdbcTemplate.execute("update orders set completed_at = null");
    }

    protected List<Integer> totals(String query, RequestPostProcessor caller) throws Exception {
        List<Map<String, Object>> periods =
                data(mockMvc.perform(get(TIME + query).with(caller)));
        return periods.stream().map(period -> (Integer) period.get("total")).toList();
    }

    protected List<Map<String, Object>> courses(String query, RequestPostProcessor caller) throws Exception {
        return data(mockMvc.perform(get(COURSE + query).with(caller)));
    }

    protected Map<String, Object> dashboard(RequestPostProcessor caller) throws Exception {
        return data(mockMvc.perform(get(DASHBOARD).with(caller)));
    }

    /** The cells of an Excel file. */
    protected List<List<Object>> rows(String path, RequestPostProcessor caller) throws Exception {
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

    protected static int sum(List<Integer> totals) {
        return totals.stream().mapToInt(Integer::intValue).sum();
    }

    /** Gives the student a course outside of any order. */
    protected void giveCourse(String email, Long course) {
        Long current = courseId;
        courseId = course;
        transaction.executeWithoutResult(_ -> enroll(email));
        courseId = current;
    }
}
