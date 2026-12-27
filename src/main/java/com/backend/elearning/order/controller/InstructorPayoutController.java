package com.backend.elearning.order.controller;

import com.backend.elearning.common.constant.Constants.PageableConstant;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.order.model.EarningVM;
import com.backend.elearning.order.model.PayoutAccountPutVM;
import com.backend.elearning.order.model.PayoutAccountVM;
import com.backend.elearning.order.model.PayoutBalanceVM;
import com.backend.elearning.order.model.PayoutVM;
import com.backend.elearning.order.service.PayoutAccountService;
import com.backend.elearning.order.service.PayoutService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Everything here belongs to the logged-in instructor. */
@RestController
@RequestMapping("/api/v1/payouts")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class InstructorPayoutController {

    PayoutService payoutService;
    PayoutAccountService payoutAccountService;

    /** The data is null until an account is saved. */
    @GetMapping("/account")
    public ResponseEntity<ApiResponse<PayoutAccountVM>> getAccount() {
        return ResponseEntity.ok(ApiResponse.success(payoutAccountService.find().orElse(null)));
    }

    @PutMapping("/account")
    public ResponseEntity<ApiResponse<PayoutAccountVM>> saveAccount(@Valid @RequestBody PayoutAccountPutVM request) {
        return ResponseEntity.ok(ApiResponse.success(payoutAccountService.save(request)));
    }

    @GetMapping("/balance")
    public ResponseEntity<ApiResponse<PayoutBalanceVM>> getBalance() {
        return ResponseEntity.ok(ApiResponse.success(payoutService.getOwnBalance()));
    }

    @GetMapping("/earnings")
    public ResponseEntity<ApiResponse<PageResponse<EarningVM>>> getEarnings(
            @RequestParam(value = "pageNum", defaultValue = PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = PageableConstant.INVALID_PAGE_SIZE)
                    @Max(value = PageableConstant.MAX_PAGE_SIZE, message = PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize) {
        return ResponseEntity.ok(ApiResponse.success(payoutService.getOwnEarnings(pageNum, pageSize)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<PayoutVM>>> getPayouts(
            @RequestParam(value = "pageNum", defaultValue = PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = PageableConstant.INVALID_PAGE_SIZE)
                    @Max(value = PageableConstant.MAX_PAGE_SIZE, message = PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize) {
        return ResponseEntity.ok(ApiResponse.success(payoutService.getOwnPayouts(pageNum, pageSize)));
    }
}
