package com.backend.elearning.analytics.controller;

import com.backend.elearning.analytics.model.Dashboard;
import com.backend.elearning.analytics.model.StatisticCourse;
import com.backend.elearning.analytics.model.StatisticTime;
import com.backend.elearning.analytics.service.StatisticService;
import com.backend.elearning.common.response.ApiResponse;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class StatisticController {

    private final StatisticService statisticService;

    public StatisticController(StatisticService statisticService) {
        this.statisticService = statisticService;
    }

    @GetMapping("/statistic/time")
    public ResponseEntity<ApiResponse<List<StatisticTime>>> getByYear(
            @RequestParam("year") int year, @RequestParam(value = "month", required = false) Integer month) {
        if (month != null) {
            List<StatisticTime> statistics = statisticService.findByMonth(month, year);
            return ResponseEntity.ok(ApiResponse.success(statistics));
        }
        List<StatisticTime> statistics = statisticService.findByYear(year);
        return ResponseEntity.ok(ApiResponse.success(statistics));
    }

    @GetMapping("/statistic/dashboard")
    public ResponseEntity<ApiResponse<Dashboard>> getDashboard() {
        Dashboard dashboard = statisticService.getDashboard();
        return ResponseEntity.ok(ApiResponse.success(dashboard));
    }

    @GetMapping("/statistic/course")
    public ResponseEntity<ApiResponse<List<StatisticCourse>>> getStatisticProductByTime(
            @RequestParam("from") String from, @RequestParam("to") String to) {

        List<StatisticCourse> statisticCourses = statisticService.getByTime(from, to);
        return ResponseEntity.ok(ApiResponse.success(statisticCourses));
    }

    @PostMapping("/statistic/time/export")
    public ResponseEntity<byte[]> exportByTime(@RequestBody List<StatisticTime> request) {
        byte[] datas = statisticService.export(request);
        HttpHeaders headers = new HttpHeaders();
        headers.add("Content-Disposition", "attachment; filename=statistics.xlsx");
        return new ResponseEntity<>(datas, headers, HttpStatus.OK);
    }

    @PostMapping("/statistic/course/export")
    public ResponseEntity<byte[]> exportByCourse(@RequestBody List<StatisticCourse> request) {
        byte[] datas = statisticService.exportByCourse(request);
        HttpHeaders headers = new HttpHeaders();
        headers.add("Content-Disposition", "attachment; filename=statistics.xlsx");
        return new ResponseEntity<>(datas, headers, HttpStatus.OK);
    }
}
