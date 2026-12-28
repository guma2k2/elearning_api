package com.backend.elearning.analytics.service;

import com.backend.elearning.analytics.internal.StatisticText;
import com.backend.elearning.analytics.model.Dashboard;
import com.backend.elearning.analytics.model.StatisticCourse;
import com.backend.elearning.analytics.model.StatisticTime;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.language.Translator;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.LocalTimes;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.service.StaffLanguages;
import com.backend.elearning.identity.service.StaffTimeZones;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.service.LearningCourseService;
import com.backend.elearning.order.api.DailyRevenueDto;
import com.backend.elearning.order.service.OrderDetailService;
import com.backend.elearning.review.service.ReviewService;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StatisticService {

    ReviewService reviewService;
    CourseService courseService;
    StudentService studentService;
    OrderDetailService orderDetailService;
    LearningCourseService learningCourseService;
    StaffTimeZones staffTimeZones;
    StaffLanguages staffLanguages;
    Translator translator;

    @Transactional(readOnly = true)
    public Dashboard getDashboard() {
        String instructorEmail = currentInstructorEmail();
        long totalStudents = instructorEmail == null
                ? studentService.findTotalStudents()
                : learningCourseService.countStudentByInstructorEmail(instructorEmail);
        return new Dashboard(
                orderDetailService.countOrdersWithSales(instructorEmail),
                reviewService.findTotalReviews(instructorEmail),
                courseService.findTotalCourses(instructorEmail),
                totalStudents);
    }

    /** Returns every month of the year or, with a month, every day of it, in the time zone of the caller. */
    @Transactional(readOnly = true)
    public List<StatisticTime> getByTime(int year, @Nullable Integer month) {
        if (month == null) {
            LocalDate start = LocalDate.of(year, Month.JANUARY, 1);
            return getRevenue(
                    start, start.plusYears(1), LocalDate::getMonthValue, Month.values().length, StatisticText.MONTH);
        }
        if (month < 1 || month > Month.values().length) {
            throw new ApplicationException(ErrorCode.INVALID_MONTH);
        }
        LocalDate start = LocalDate.of(year, month, 1);
        return getRevenue(
                start, start.plusMonths(1), LocalDate::getDayOfMonth, start.lengthOfMonth(), StatisticText.DAY);
    }

    private List<StatisticTime> getRevenue(
            LocalDate start, LocalDate end, Function<LocalDate, Integer> periodOf, int periods, String nameKey) {
        Map<Integer, Long> totals =
                orderDetailService
                        .findDailyRevenue(start, end, staffTimeZones.ofCaller(), currentInstructorEmail())
                        .stream()
                        .collect(Collectors.groupingBy(
                                day -> periodOf.apply(day.date()), Collectors.summingLong(DailyRevenueDto::total)));
        Locale language = staffLanguages.ofCaller();
        return IntStream.rangeClosed(1, periods)
                .mapToObj(period -> new StatisticTime(
                        translator.translate(language, nameKey, period), totals.getOrDefault(period, 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StatisticCourse> getByCourse(LocalDateTime from, LocalDateTime to) {
        if (from.isAfter(to)) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        ZoneId zone = staffTimeZones.ofCaller();
        // The whole last second counts, because the time of an order has microseconds.
        return orderDetailService
                .findCourseRevenue(
                        LocalTimes.toInstant(from, zone),
                        LocalTimes.toInstant(to, zone).plusSeconds(1),
                        currentInstructorEmail())
                .stream()
                .map(dto -> new StatisticCourse(dto.courseId(), dto.course(), dto.quantity(), dto.price()))
                .toList();
    }

    public byte[] exportByTime(int year, @Nullable Integer month) {
        return toExcelByTime(getByTime(year, month));
    }

    public byte[] exportByCourse(LocalDateTime from, LocalDateTime to) {
        return toExcelByCourse(getByCourse(from, to));
    }

    /** Null for an admin, who sees the courses of everyone. */
    private static @Nullable String currentInstructorEmail() {
        return SecurityUtils.currentUserHasAuthority(ERole.ROLE_ADMIN.name()) ? null : SecurityUtils.currentUserEmail();
    }

    private byte[] toExcelByTime(List<StatisticTime> datas) {
        Locale language = staffLanguages.ofCaller();
        Workbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet(translator.translate(language, StatisticText.SHEET));

        // Create Header Row
        Row headerRow = sheet.createRow(0);
        CellStyle headerStyle = workbook.createCellStyle();
        Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        headerStyle.setFont(headerFont);

        Cell headerCell = headerRow.createCell(0);
        headerCell.setCellValue(translator.translate(language, StatisticText.Title.NUMBER));
        headerCell.setCellStyle(headerStyle);

        headerCell = headerRow.createCell(1);
        headerCell.setCellValue(translator.translate(language, StatisticText.Title.PERIOD));
        headerCell.setCellStyle(headerStyle);

        headerCell = headerRow.createCell(2);
        headerCell.setCellValue(translator.translate(language, StatisticText.Title.TOTAL));
        headerCell.setCellStyle(headerStyle);

        // Populate Data Rows
        int rowIdx = 1;
        for (StatisticTime stat : datas) {
            Row row = sheet.createRow(rowIdx);
            row.createCell(0).setCellValue(rowIdx);
            row.createCell(1).setCellValue(stat.name());
            row.createCell(2).setCellValue(stat.total());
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
            log.error("Could not write an Excel file", e);
            throw new ApplicationException(ErrorCode.EXPORT_FAILED);
        }
        return outputStream.toByteArray();
    }

    private byte[] toExcelByCourse(List<StatisticCourse> datas) {
        Locale language = staffLanguages.ofCaller();
        Workbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet(translator.translate(language, StatisticText.SHEET));

        // Create Header Row
        Row headerRow = sheet.createRow(0);
        CellStyle headerStyle = workbook.createCellStyle();
        Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        headerStyle.setFont(headerFont);

        Cell headerCell = headerRow.createCell(0);
        headerCell.setCellValue(translator.translate(language, StatisticText.Title.NUMBER));
        headerCell.setCellStyle(headerStyle);

        headerCell = headerRow.createCell(1);
        headerCell.setCellValue(translator.translate(language, StatisticText.Title.COURSE));
        headerCell.setCellStyle(headerStyle);

        headerCell = headerRow.createCell(2);
        headerCell.setCellValue(translator.translate(language, StatisticText.Title.QUANTITY));
        headerCell.setCellStyle(headerStyle);

        headerCell = headerRow.createCell(3);
        headerCell.setCellValue(translator.translate(language, StatisticText.Title.TOTAL));
        headerCell.setCellStyle(headerStyle);

        // Populate Data Rows
        int rowIdx = 1;
        for (StatisticCourse stat : datas) {
            Row row = sheet.createRow(rowIdx);
            row.createCell(0).setCellValue(rowIdx);
            row.createCell(1).setCellValue(stat.course());
            row.createCell(2).setCellValue(stat.quantity());
            row.createCell(3).setCellValue(stat.price());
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
            log.error("Could not write an Excel file", e);
            throw new ApplicationException(ErrorCode.EXPORT_FAILED);
        }
        return outputStream.toByteArray();
    }
}
