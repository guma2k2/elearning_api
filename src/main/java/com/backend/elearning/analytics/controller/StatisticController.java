package com.backend.elearning.analytics.controller;

import com.backend.elearning.analytics.model.Dashboard;
import com.backend.elearning.analytics.model.StatisticCourse;
import com.backend.elearning.analytics.model.StatisticTime;
import com.backend.elearning.analytics.service.StatisticService;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.util.DateTimeUtils;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Required parameters are not required by Spring, because a missing one would return internal_error. */
@RestController
@RequestMapping("/api/v1")
public class StatisticController {

    private static final String YEAR_REQUIRED = "year must not be null";
    private static final String INVALID_YEAR = "year must be from 1 to 9999";
    private static final int MAX_YEAR = 9999;
    private static final String FROM_REQUIRED = "from must not be null";
    private static final String TO_REQUIRED = "to must not be null";

    private final StatisticService statisticService;

    public StatisticController(StatisticService statisticService) {
        this.statisticService = statisticService;
    }

    @GetMapping("/statistic/time")
    public ResponseEntity<ApiResponse<List<StatisticTime>>> getByTime(
            @RequestParam(value = "year", required = false)
                    @NotNull(message = YEAR_REQUIRED)
                    @Min(value = 1, message = INVALID_YEAR)
                    @Max(value = MAX_YEAR, message = INVALID_YEAR)
                    Integer year,
            @RequestParam(value = "month", required = false) Integer month) {
        return ResponseEntity.ok(ApiResponse.success(statisticService.getByTime(year, month)));
    }

    @GetMapping("/statistic/dashboard")
    public ResponseEntity<ApiResponse<Dashboard>> getDashboard() {
        Dashboard dashboard = statisticService.getDashboard();
        return ResponseEntity.ok(ApiResponse.success(dashboard));
    }

    @GetMapping("/statistic/course")
    public ResponseEntity<ApiResponse<List<StatisticCourse>>> getByCourse(
            @RequestParam(value = "from", required = false)
                    @NotNull(message = FROM_REQUIRED)
                    @DateTimeFormat(pattern = DateTimeUtils.PATTERN_REQUEST)
                    LocalDateTime from,
            @RequestParam(value = "to", required = false)
                    @NotNull(message = TO_REQUIRED)
                    @DateTimeFormat(pattern = DateTimeUtils.PATTERN_REQUEST)
                    LocalDateTime to) {
        return ResponseEntity.ok(ApiResponse.success(statisticService.getByCourse(from, to)));
    }

    @GetMapping("/statistic/time/export")
    public ResponseEntity<byte[]> exportByTime(
            @RequestParam(value = "year", required = false)
                    @NotNull(message = YEAR_REQUIRED)
                    @Min(value = 1, message = INVALID_YEAR)
                    @Max(value = MAX_YEAR, message = INVALID_YEAR)
                    Integer year,
            @RequestParam(value = "month", required = false) Integer month) {
        return excelFile(statisticService.exportByTime(year, month));
    }

    @GetMapping("/statistic/course/export")
    public ResponseEntity<byte[]> exportByCourse(
            @RequestParam(value = "from", required = false)
                    @NotNull(message = FROM_REQUIRED)
                    @DateTimeFormat(pattern = DateTimeUtils.PATTERN_REQUEST)
                    LocalDateTime from,
            @RequestParam(value = "to", required = false)
                    @NotNull(message = TO_REQUIRED)
                    @DateTimeFormat(pattern = DateTimeUtils.PATTERN_REQUEST)
                    LocalDateTime to) {
        return excelFile(statisticService.exportByCourse(from, to));
    }

    private static ResponseEntity<byte[]> excelFile(byte[] content) {
        HttpHeaders headers = new HttpHeaders();
        headers.add("Content-Disposition", "attachment; filename=statistics.xlsx");
        return new ResponseEntity<>(content, headers, HttpStatus.OK);
    }
}
