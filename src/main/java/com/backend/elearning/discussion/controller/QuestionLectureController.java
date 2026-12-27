package com.backend.elearning.discussion.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.discussion.model.QuestionLectureGetVM;
import com.backend.elearning.discussion.model.QuestionLecturePostVM;
import com.backend.elearning.discussion.model.QuestionLecturePutVM;
import com.backend.elearning.discussion.model.QuestionLectureVM;
import com.backend.elearning.discussion.service.QuestionLectureService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class QuestionLectureController {

    private final QuestionLectureService questionLectureService;

    public QuestionLectureController(QuestionLectureService questionLectureService) {
        this.questionLectureService = questionLectureService;
    }

    @PostMapping("/question-lecture")
    public ResponseEntity<ApiResponse<QuestionLectureVM>> create(
            @Valid @RequestBody QuestionLecturePostVM questionLecturePostVM) {
        QuestionLectureVM questionLectureVM = questionLectureService.create(questionLecturePostVM);
        return ResponseEntity.ok(ApiResponse.success(questionLectureVM));
    }

    @PutMapping("/question-lecture/{id}")
    public ResponseEntity<ApiResponse<QuestionLectureVM>> update(
            @Valid @RequestBody QuestionLecturePutVM questionLecturePutVM, @PathVariable("id") Long id) {
        QuestionLectureVM questionLectureVM = questionLectureService.update(questionLecturePutVM, id);
        return ResponseEntity.ok(ApiResponse.success(questionLectureVM));
    }

    @DeleteMapping("/question-lecture/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("id") Long id) {
        questionLectureService.delete(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @GetMapping("/question-lecture/{id}")
    public ResponseEntity<ApiResponse<QuestionLectureGetVM>> getById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(ApiResponse.success(questionLectureService.getById(id)));
    }

    @GetMapping("/question-lecture/lectures/{lectureId}")
    public ResponseEntity<ApiResponse<PageResponse<QuestionLectureGetVM>>> getByLectureId(
            @PathVariable("lectureId") Long lectureId,
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize) {
        PageResponse<QuestionLectureGetVM> response =
                questionLectureService.getByLectureId(lectureId, pageNum, pageSize);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/question-lecture/course/{courseId}")
    public ResponseEntity<ApiResponse<PageResponse<QuestionLectureGetVM>>> getByCourseId(
            @PathVariable("courseId") Long courseId,
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize) {
        PageResponse<QuestionLectureGetVM> response = questionLectureService.getByCourse(courseId, pageNum, pageSize);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/question-lecture/section/{sectionId}")
    public ResponseEntity<ApiResponse<PageResponse<QuestionLectureGetVM>>> getBySection(
            @PathVariable("sectionId") Long sectionId,
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize) {
        PageResponse<QuestionLectureGetVM> response = questionLectureService.getBySection(sectionId, pageNum, pageSize);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
