package com.backend.elearning.analytics.service;

import com.backend.elearning.analytics.model.Dashboard;
import com.backend.elearning.analytics.model.Statistic;
import com.backend.elearning.analytics.model.StatisticCourse;
import com.backend.elearning.analytics.model.StatisticTime;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.learning.service.LearningCourseService;
import com.backend.elearning.order.service.OrderDetailService;
import com.backend.elearning.order.service.OrderService;
import com.backend.elearning.payment.service.PaymentService;
import com.backend.elearning.review.service.ReviewService;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class StatisticService {

    private final PaymentService paymentService;

    private static final String MONTH_PATTERN = "Th %d";

    private static final String DAY_PATTERN = "Day %d";

    private final OrderService orderService;
    private final ReviewService reviewService;
    private final CourseService courseService;
    private final StudentService studentService;
    private final OrderDetailService orderDetailService;
    private final LearningCourseService learningCourseService;
    private final UserService userService;

    public StatisticService(
            PaymentService paymentService,
            OrderService orderService,
            ReviewService reviewService,
            CourseService courseService,
            StudentService studentService,
            OrderDetailService orderDetailService,
            LearningCourseService learningCourseService,
            UserService userService) {
        this.paymentService = paymentService;
        this.orderService = orderService;
        this.reviewService = reviewService;
        this.courseService = courseService;
        this.studentService = studentService;
        this.orderDetailService = orderDetailService;
        this.learningCourseService = learningCourseService;
        this.userService = userService;
    }

    public List<StatisticCourse> getByTime(String from, String to) {
        LocalDateTime fromTime = DateTimeUtils.convertStringToLocalDateTime(from, DateTimeUtils.NORMAL_TYPE);
        LocalDateTime toTime = DateTimeUtils.convertStringToLocalDateTime(to, DateTimeUtils.NORMAL_TYPE);
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userService.findEntityByEmail(email).orElseThrow();
        if (user.getRole().equals(ERole.ROLE_ADMIN)) {
            return orderDetailService.getStatisticByTime(fromTime, toTime, null).stream()
                    .map(dto -> new StatisticCourse(dto.course(), dto.quantity(), dto.price()))
                    .toList();
        }
        return orderDetailService.getStatisticByTime(fromTime, toTime, email).stream()
                .map(dto -> new StatisticCourse(dto.course(), dto.quantity(), dto.price()))
                .toList();
    }

    public Dashboard getDashboard() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userService.findEntityByEmail(email).orElseThrow();

        if (user.getRole().equals(ERole.ROLE_ADMIN)) {
            long totalReviews = reviewService.findTotalReviews(null);
            long totalCourses = courseService.findTotalCourses(null);
            long totalOrders = orderService.findTotalOrders();
            long totalStudents = studentService.findTotalStudents();
            return new Dashboard(totalOrders, totalReviews, totalCourses, totalStudents);
        }
        Long totalReviews = reviewService.findTotalReviews(email);
        Long totalCourses = courseService.findTotalCourses(email);
        Long totalOrders = orderDetailService.countByInstructor(email);
        Long totalStudents = learningCourseService.countStudentByInstructorEmail(email);
        return new Dashboard(totalOrders, totalReviews, totalCourses, totalStudents);
    }

    public List<StatisticTime> findByYear(int year) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userService.findEntityByEmail(email).orElseThrow();

        if (user.getRole().equals(ERole.ROLE_ADMIN)) {
            email = null;
        }
        int numberMonthOfYear = 12;
        List<StatisticTime> statisticTimes = new ArrayList<>();
        List<Statistic> statistics = email != null
                ? orderDetailService.findStatisticByYearAndEmail(year, email).stream()
                        .map(dto -> new Statistic(dto.time(), dto.total()))
                        .toList()
                : paymentService.findStatisticByYear(year).stream()
                        .map(dto -> new Statistic(dto.time(), dto.total()))
                        .toList();
        for (Statistic statistic : statistics) {
            String name = String.format(MONTH_PATTERN, statistic.getTime());
            Long total = statistic.getTotal() / 100;
            StatisticTime statisticTime = new StatisticTime(name, total);
            statisticTimes.add(statisticTime);
        }
        for (int month = 1; month <= numberMonthOfYear; month++) {
            String name = String.format(MONTH_PATTERN, month);
            StatisticTime statisticTime = new StatisticTime(name);
            if (!statisticTimes.contains(statisticTime)) {
                statisticTimes.add(new StatisticTime(name, 0L));
            }
        }
        statisticTimes.sort((o1, o2) -> {
            int number1 = extractNumber(o1.getName());
            int number2 = extractNumber(o2.getName());
            return Integer.compare(number1, number2);
        });
        return statisticTimes;
    }

    public List<StatisticTime> findByMonth(int month, int year) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userService.findEntityByEmail(email).orElseThrow();

        if (user.getRole().equals(ERole.ROLE_ADMIN)) {
            email = null;
        }
        int numberOfDayInMonth = getNumberOfDaysInMonth(year, month);
        log.info(numberOfDayInMonth + "");
        List<StatisticTime> statisticTimes = new ArrayList<>();
        List<Statistic> statistics = email != null
                ? orderDetailService.findStatisticByMonthAndYearAndEmail(month, year, email).stream()
                        .map(dto -> new Statistic(dto.time(), dto.total()))
                        .toList()
                : paymentService.findStatisticByMonthAndYear(month, year).stream()
                        .map(dto -> new Statistic(dto.time(), dto.total()))
                        .toList();
        for (Statistic statistic : statistics) {
            String name = String.format(DAY_PATTERN, statistic.getTime());
            Long total = statistic.getTotal() / 100;
            StatisticTime statisticTime = new StatisticTime(name, total);
            statisticTimes.add(statisticTime);
        }
        for (int day = 1; day <= numberOfDayInMonth; day++) {
            String name = String.format(DAY_PATTERN, day);
            StatisticTime statisticTime = new StatisticTime(name);
            if (!statisticTimes.contains(statisticTime)) {
                statisticTimes.add(new StatisticTime(name, 0L));
            }
        }
        statisticTimes.sort((o1, o2) -> {
            int number1 = extractNumber(o1.getName());
            int number2 = extractNumber(o2.getName());
            return Integer.compare(number1, number2);
        });
        return statisticTimes;
    }

    public int getNumberOfDaysInMonth(int year, int month) {
        if (month < 1 || month > 12) {
            throw new ApplicationException(ErrorCode.INVALID_MONTH);
        }
        YearMonth yearMonth = YearMonth.of(year, month);
        return yearMonth.lengthOfMonth();
    }

    private int extractNumber(String name) {
        String numberString = name.replaceAll("\\D+", ""); // Remove all non-digit characters
        return Integer.parseInt(numberString); // Convert the remaining string to an integer
    }

    public byte[] export(List<StatisticTime> datas) {

        Workbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet("Statistics");

        // Create Header Row
        Row headerRow = sheet.createRow(0);
        CellStyle headerStyle = workbook.createCellStyle();
        Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        headerStyle.setFont(headerFont);

        Cell headerCell = headerRow.createCell(0);
        headerCell.setCellValue("Stt");
        headerCell.setCellStyle(headerStyle);

        headerCell = headerRow.createCell(1);
        headerCell.setCellValue("Thời gian");
        headerCell.setCellStyle(headerStyle);

        headerCell = headerRow.createCell(2);
        headerCell.setCellValue("Tổng tiền (đồng)");
        headerCell.setCellStyle(headerStyle);

        // Populate Data Rows
        int rowIdx = 1;
        for (StatisticTime stat : datas) {
            Row row = sheet.createRow(rowIdx);
            row.createCell(0).setCellValue(rowIdx);
            row.createCell(1).setCellValue(stat.getName());
            row.createCell(2).setCellValue(stat.getTotal() / 100);
            rowIdx++;
        }

        // Auto-size Columns
        sheet.autoSizeColumn(0);
        sheet.autoSizeColumn(1);

        // Write to ByteArrayOutputStream
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try {
            workbook.write(outputStream);
            workbook.close();

        } catch (IOException e) {
            throw new ApplicationException(ErrorCode.EXPORT_FAILED, e.getMessage());
        }
        return outputStream.toByteArray();
    }

    public byte[] exportByCourse(List<StatisticCourse> datas) {
        Workbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet("Statistics");

        // Create Header Row
        Row headerRow = sheet.createRow(0);
        CellStyle headerStyle = workbook.createCellStyle();
        Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        headerStyle.setFont(headerFont);

        Cell headerCell = headerRow.createCell(0);
        headerCell.setCellValue("Stt");
        headerCell.setCellStyle(headerStyle);

        headerCell = headerRow.createCell(1);
        headerCell.setCellValue("Tên khóa học");
        headerCell.setCellStyle(headerStyle);

        headerCell = headerRow.createCell(2);
        headerCell.setCellValue("Số lượng");
        headerCell.setCellStyle(headerStyle);

        headerCell = headerRow.createCell(3);
        headerCell.setCellValue("Tổng tiền (đồng)");
        headerCell.setCellStyle(headerStyle);

        // Populate Data Rows
        int rowIdx = 1;
        for (StatisticCourse stat : datas) {
            Row row = sheet.createRow(rowIdx);
            row.createCell(0).setCellValue(rowIdx);
            row.createCell(1).setCellValue(stat.getCourse());
            row.createCell(2).setCellValue(stat.getQuantity());
            row.createCell(3).setCellValue(stat.getPrice());
            rowIdx++;
        }

        // Auto-size Columns
        sheet.autoSizeColumn(0);
        sheet.autoSizeColumn(1);
        sheet.autoSizeColumn(2);

        // Write to ByteArrayOutputStream
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try {
            workbook.write(outputStream);
            workbook.close();

        } catch (IOException e) {
            throw new ApplicationException(ErrorCode.EXPORT_FAILED, e.getMessage());
        }
        return outputStream.toByteArray();
    }
}
