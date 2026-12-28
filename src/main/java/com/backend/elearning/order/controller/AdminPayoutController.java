package com.backend.elearning.order.controller;

import com.backend.elearning.common.constant.Constants.PageableConstant;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.AdminPayoutVM;
import com.backend.elearning.order.model.PayoutDueVM;
import com.backend.elearning.order.model.PayoutPostVM;
import com.backend.elearning.order.service.PayoutService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.YearMonth;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/payouts")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AdminPayoutController {

    PayoutService payoutService;

    @GetMapping("/due")
    public ResponseEntity<ApiResponse<PageResponse<PayoutDueVM>>> getDue(
            // Not required by Spring, because a missing parameter would return internal_error.
            @RequestParam(value = "month", required = false) @NotNull(message = "{validation.month.not_null}")
                    YearMonth month,
            @RequestParam(value = "pageNum", defaultValue = PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = PageableConstant.INVALID_PAGE_SIZE)
                    @Max(value = PageableConstant.MAX_PAGE_SIZE, message = PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize) {
        return ResponseEntity.ok(ApiResponse.success(payoutService.getDue(month, pageNum, pageSize)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminPayoutVM>> markPaid(@Valid @RequestBody PayoutPostVM request) {
        return ResponseEntity.ok(ApiResponse.success(payoutService.markPaid(request)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AdminPayoutVM>>> getPayouts(
            @RequestParam(value = "pageNum", defaultValue = PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = PageableConstant.INVALID_PAGE_SIZE)
                    @Max(value = PageableConstant.MAX_PAGE_SIZE, message = PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize) {
        return ResponseEntity.ok(ApiResponse.success(payoutService.getPayouts(pageNum, pageSize)));
    }
}
