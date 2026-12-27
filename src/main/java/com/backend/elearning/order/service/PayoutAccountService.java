package com.backend.elearning.order.service;

import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.identity.service.StaffAccountService;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.order.internal.PayoutAccountRepository;
import com.backend.elearning.order.model.PayoutAccountPutVM;
import com.backend.elearning.order.model.PayoutAccountVM;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

/** The bank account of the logged-in instructor. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PayoutAccountService {

    PayoutAccountRepository accountRepository;
    UserService userService;
    StaffAccountService staffAccountService;
    VietnamClock clock;

    /** Empty until an account is saved. */
    public Optional<PayoutAccountVM> find() {
        return accountRepository.findById(currentInstructorId()).map(PayoutAccountVM::fromModel);
    }

    /** Needs the password, so a stolen session cannot send the money to another account. */
    public PayoutAccountVM save(PayoutAccountPutVM request) {
        // Not in one transaction with the save, because the attempts are counted in Redis.
        staffAccountService.requireCurrentPassword(request.currentPassword());
        accountRepository.upsert(
                currentInstructorId(), request.bankName(), request.accountNumber(), request.accountName(), clock.now());
        return new PayoutAccountVM(request.bankName(), request.accountNumber(), request.accountName());
    }

    private Long currentInstructorId() {
        return userService.getByEmail(SecurityUtils.currentUserEmail()).getId();
    }
}
