package com.backend.elearning.discussion.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.discussion.model.AnswerLecture;
import com.backend.elearning.discussion.model.AnswerPutVM;
import com.backend.elearning.discussion.model.UserAnswerPostVM;
import com.backend.elearning.discussion.service.UserAnswerService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class UserAnswerController {

    private final UserAnswerService userAnswerService;

    public UserAnswerController(UserAnswerService userAnswerService) {
        this.userAnswerService = userAnswerService;
    }

    @PostMapping("/user-answer")
    public ResponseEntity<ApiResponse<AnswerLecture>> create(@Valid @RequestBody UserAnswerPostVM userAnswerPostVM) {
        AnswerLecture userAnswerVM = userAnswerService.create(userAnswerPostVM);
        return ResponseEntity.ok(ApiResponse.success(userAnswerVM));
    }

    @PutMapping("/user-answer/{id}")
    public ResponseEntity<ApiResponse<AnswerLecture>> update(
            @Valid @RequestBody AnswerPutVM answerPutVM, @PathVariable("id") Long id) {
        AnswerLecture studentAnswerVM = userAnswerService.update(answerPutVM, id);
        return ResponseEntity.ok(ApiResponse.success(studentAnswerVM));
    }

    @DeleteMapping("/user-answer/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("id") Long id) {
        userAnswerService.delete(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
