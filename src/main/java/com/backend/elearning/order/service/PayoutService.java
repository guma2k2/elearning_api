package com.backend.elearning.order.service;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.UtcClock;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.service.StaffTimeZones;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.order.internal.InstructorEarningRepository;
import com.backend.elearning.order.internal.PayoutAccountRepository;
import com.backend.elearning.order.internal.PayoutRepository;
import com.backend.elearning.order.model.AdminPayoutVM;
import com.backend.elearning.order.model.EarningVM;
import com.backend.elearning.order.model.InstructorEarning;
import com.backend.elearning.order.model.Payout;
import com.backend.elearning.order.model.PayoutAccount;
import com.backend.elearning.order.model.PayoutBalanceVM;
import com.backend.elearning.order.model.PayoutDueVM;
import com.backend.elearning.order.model.PayoutPostVM;
import com.backend.elearning.order.model.PayoutVM;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What instructors are owed and were paid. Admins transfer the money outside the system. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PayoutService {

    /** The last time zone in which a month ends. */
    private static final ZoneId LAST_TIME_ZONE = ZoneId.of("Etc/GMT+12");

    InstructorEarningRepository earningRepository;
    PayoutRepository payoutRepository;
    PayoutAccountRepository accountRepository;
    UserService userService;
    UtcClock clock;

    @Transactional(readOnly = true)
    public PageResponse<PayoutDueVM> getDue(YearMonth month, int pageNum, int pageSize) {
        requireFinished(month);
        List<String> timezones = earningRepository.findTimeZonesOfUnpaid();
        Instant[] monthEnds = timezones.stream()
                .map(timezone -> startOf(month.plusMonths(1), ZoneId.of(timezone)))
                .toArray(Instant[]::new);
        Page<PayoutDueVM> due = earningRepository
                .findDue(timezones.toArray(String[]::new), monthEnds, PageRequest.of(pageNum, pageSize))
                .map(PayoutDueVM::fromProjection);
        return PageResponse.from(due, due.getContent());
    }

    /** Pays everything that is unpaid up to the end of the month in the time zone of the instructor. */
    @Transactional
    public AdminPayoutVM markPaid(PayoutPostVM request) {
        requireFinished(request.month());
        Long instructorId = request.instructorId();
        User instructor = userService
                .findEntityById(instructorId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND, instructorId));
        List<InstructorEarning> earnings = earningRepository.findUnpaidForUpdate(
                instructorId, startOf(request.month().plusMonths(1), StaffTimeZones.of(instructor)));
        if (earnings.isEmpty()) {
            throw new ApplicationException(ErrorCode.PAYOUT_NOTHING_TO_PAY, instructorId);
        }
        PayoutAccount account = accountRepository
                .findById(instructorId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.PAYOUT_ACCOUNT_MISSING, instructorId));
        long amount = earnings.stream().mapToLong(InstructorEarning::getAmount).sum();
        if (request.amount().compareTo(BigDecimal.valueOf(amount)) != 0) {
            throw new ApplicationException(ErrorCode.PAYOUT_AMOUNT_CHANGED, amount);
        }
        Payout payout = payoutRepository.save(Payout.builder()
                .instructor(instructor)
                .month(request.month().atDay(1))
                .amount(amount)
                .reference(request.reference())
                .bankName(account.getBankName())
                .accountNumber(account.getAccountNumber())
                .accountName(account.getAccountName())
                .paidAt(clock.now())
                .paidBy(currentUserId())
                .build());
        earningRepository.markPaid(
                earnings.stream().map(InstructorEarning::getId).toList(), payout);
        return AdminPayoutVM.fromModel(payout);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminPayoutVM> getPayouts(int pageNum, int pageSize) {
        Page<Payout> payouts = payoutRepository.findAllByOrderByPaidAtDescIdDesc(PageRequest.of(pageNum, pageSize));
        return PageResponse.from(payouts, payouts.map(AdminPayoutVM::fromModel).getContent());
    }

    @Transactional(readOnly = true)
    public PayoutBalanceVM getOwnBalance() {
        User instructor = userService.getByEmail(SecurityUtils.currentUserEmail());
        ZoneId zone = StaffTimeZones.of(instructor);
        return earningRepository.findBalance(instructor.getId(), startOf(currentMonth(zone), zone));
    }

    @Transactional(readOnly = true)
    public PageResponse<EarningVM> getOwnEarnings(int pageNum, int pageSize) {
        Page<EarningVM> earnings =
                earningRepository.findByInstructorId(currentUserId(), PageRequest.of(pageNum, pageSize));
        return PageResponse.from(earnings, earnings.getContent());
    }

    @Transactional(readOnly = true)
    public PageResponse<PayoutVM> getOwnPayouts(int pageNum, int pageSize) {
        Page<Payout> payouts = payoutRepository.findByInstructorIdOrderByPaidAtDescIdDesc(
                currentUserId(), PageRequest.of(pageNum, pageSize));
        return PageResponse.from(payouts, payouts.map(PayoutVM::fromModel).getContent());
    }

    /** Everywhere, because the instructors of one list can have different time zones. */
    private void requireFinished(YearMonth month) {
        if (!month.isBefore(currentMonth(LAST_TIME_ZONE))) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
    }

    private YearMonth currentMonth(ZoneId zone) {
        return YearMonth.from(clock.now().atZone(zone));
    }

    private static Instant startOf(YearMonth month, ZoneId zone) {
        return month.atDay(1).atStartOfDay(zone).toInstant();
    }

    private Long currentUserId() {
        return userService.getByEmail(SecurityUtils.currentUserEmail()).getId();
    }
}
