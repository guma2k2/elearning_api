package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.util.LocalTimes;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.identity.service.StaffTimeZones;
import com.backend.elearning.order.model.CourseAssignPromotion;
import com.backend.elearning.order.model.Promotion;
import com.backend.elearning.order.model.PromotionPostVM;
import com.backend.elearning.order.model.PromotionVM;
import com.backend.elearning.order.service.PromotionService;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
public class PromotionServiceImpl implements PromotionService {

    private final PromotionRepository promotionRepository;
    private final CourseService courseService;
    private final StaffTimeZones staffTimeZones;

    @Override
    @Transactional
    public PromotionVM create(PromotionPostVM promotionPostVM) {
        return save(new Promotion(), promotionPostVM, toPeriod(promotionPostVM));
    }

    @Override
    @CacheEvict(cacheNames = OrderCacheConfig.BEST_SELLERS, allEntries = true)
    @Transactional
    public PromotionVM update(PromotionPostVM promotionPostVM, Long id) {
        promotionRepository.lockCoursesAndDates();
        Promotion promotion = find(id);
        Period period = toPeriod(promotionPostVM);
        if (promotionRepository.existsOverlapOfAnyCourse(id, period.start(), period.end())) {
            throw new ApplicationException(ErrorCode.PROMOTION_CONFLICT);
        }
        clearCachedPricesAfterCommit();
        return save(promotion, promotionPostVM, period);
    }

    @Override
    @CacheEvict(cacheNames = OrderCacheConfig.BEST_SELLERS, allEntries = true)
    @Transactional
    public void addCourseToPromotion(Long promotionId, Long courseId) {
        promotionRepository.lockCoursesAndDates();
        Promotion promotion = find(promotionId);
        Course course = findCourse(courseId);
        if (promotionRepository.existsOverlap(courseId, promotion.getStartTime(), promotion.getEndTime())) {
            throw new ApplicationException(ErrorCode.PROMOTION_CONFLICT);
        }
        promotion.getCourses().add(course);
        clearCachedPricesAfterCommit();
    }

    @Override
    @CacheEvict(cacheNames = OrderCacheConfig.BEST_SELLERS, allEntries = true)
    @Transactional
    public void removeCourseFromPromotion(Long promotionId, Long courseId) {
        promotionRepository.lockCoursesAndDates();
        find(promotionId).getCourses().remove(findCourse(courseId));
        clearCachedPricesAfterCommit();
    }

    @Override
    @Transactional
    public void deletePromotion(Long promotionId) {
        promotionRepository.lockCoursesAndDates();
        Promotion promotion = find(promotionId);
        if (!promotion.getCourses().isEmpty()) {
            throw new ApplicationException(ErrorCode.PROMOTION_HAS_COURSES);
        }
        promotionRepository.delete(promotion);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PromotionVM> getPageablePromotions(int pageNum, int pageSize) {
        // By id, because promotions from before created_at was added have none.
        Page<Promotion> promotions = promotionRepository.findAll(
                PageRequest.of(pageNum, pageSize, Sort.by("id").descending()));
        return PageResponse.from(
                promotions, promotions.map(PromotionVM::fromModel).getContent());
    }

    @Override
    @Transactional(readOnly = true)
    public List<CourseAssignPromotion> getAssignableCourses(Long promotionId) {
        find(promotionId);
        return promotionRepository.findAssignableCourses(promotionId);
    }

    private Promotion find(Long id) {
        return promotionRepository
                .findById(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.PROMOTION_NOT_FOUND, id));
    }

    private Course findCourse(Long id) {
        return courseService
                .findEntityById(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, id));
    }

    private Period toPeriod(PromotionPostVM promotionPostVM) {
        ZoneId zone = staffTimeZones.ofRequest(promotionPostVM.timezone());
        Period period = new Period(
                LocalTimes.toInstant(promotionPostVM.startTime(), zone),
                LocalTimes.toInstant(promotionPostVM.endTime(), zone));
        if (!period.start().isBefore(period.end())) {
            throw new ApplicationException(ErrorCode.PROMOTION_INVALID_DATE_RANGE);
        }
        return period;
    }

    private PromotionVM save(Promotion promotion, PromotionPostVM promotionPostVM, Period period) {
        promotion.setName(promotionPostVM.name());
        promotion.setDiscountPercent(promotionPostVM.discountPercent());
        promotion.setStartTime(period.start());
        promotion.setEndTime(period.end());
        return PromotionVM.fromModel(promotionRepository.saveAndFlush(promotion));
    }

    private record Period(Instant start, Instant end) {}

    /** Before the commit, a search could still read the old price and cache it again. */
    private void clearCachedPricesAfterCommit() {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                courseService.clearCachedLists();
            }
        });
    }
}
