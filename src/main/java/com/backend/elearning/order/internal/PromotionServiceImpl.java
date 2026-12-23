package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.order.model.Promotion;
import com.backend.elearning.order.model.PromotionPostVM;
import com.backend.elearning.order.model.PromotionVM;
import com.backend.elearning.order.service.PromotionService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PromotionServiceImpl implements PromotionService {

    private final PromotionRepository promotionRepository;
    private final CourseService courseService;

    public PromotionServiceImpl(PromotionRepository promotionRepository, CourseService courseService) {
        this.promotionRepository = promotionRepository;
        this.courseService = courseService;
    }

    @Override
    public PromotionVM create(PromotionPostVM promotionPostVM) {
        LocalDateTime startTime =
                DateTimeUtils.convertStringToLocalDateTime(promotionPostVM.startTime(), DateTimeUtils.NORMAL_TYPE);
        LocalDateTime endTime =
                DateTimeUtils.convertStringToLocalDateTime(promotionPostVM.endTime(), DateTimeUtils.NORMAL_TYPE);

        if (startTime.isAfter(endTime)) {
            throw new ApplicationException(ErrorCode.PROMOTION_INVALID_DATE_RANGE);
        }
        Promotion promotion = Promotion.builder()
                .discountPercent(promotionPostVM.discountPercent())
                .name(promotionPostVM.name())
                .startTime(startTime)
                .endTime(endTime)
                .build();

        Promotion savedPromotion = promotionRepository.saveAndFlush(promotion);
        return PromotionVM.fromModel(savedPromotion);
    }

    @Override
    public PromotionVM update(PromotionPostVM promotionPostVM, Long id) {
        Promotion promotion = promotionRepository
                .findById(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.PROMOTION_NOT_FOUND, id));
        LocalDateTime startTime =
                DateTimeUtils.convertStringToLocalDateTime(promotionPostVM.startTime(), DateTimeUtils.NORMAL_TYPE);
        LocalDateTime endTime =
                DateTimeUtils.convertStringToLocalDateTime(promotionPostVM.endTime(), DateTimeUtils.NORMAL_TYPE);

        if (startTime.isAfter(endTime)) {
            throw new ApplicationException(ErrorCode.PROMOTION_INVALID_DATE_RANGE);
        }
        promotion.setName(promotionPostVM.name());
        promotion.setStartTime(startTime);
        promotion.setEndTime(endTime);
        promotion.setDiscountPercent(promotionPostVM.discountPercent());
        Promotion savedPromotion = promotionRepository.saveAndFlush(promotion);
        return PromotionVM.fromModel(savedPromotion);
    }

    @Override
    public void addCourseToPromotion(Long promotionId, Long courseId) {
        Promotion newPromotion = promotionRepository
                .findById(promotionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.PROMOTION_NOT_FOUND, ""));

        // Fetch the course
        Course course = courseService
                .findEntityById(courseId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, ""));

        LocalDateTime now = LocalDateTime.now();
        //        if (now.isBefore(newPromotion.getEndTime()) || now.isAfter(newPromotion.getStartTime())) {
        //            throw new BadRequestException("Cannot add course to promotion outside the valid time range.");
        //        }

        // Check if the course is already in a conflicting promotion
        List<Promotion> currentPromotions = promotionRepository.findByCourseId(courseId);
        for (Promotion existingPromotion : currentPromotions) {
            if (isTimeOverlapping(
                    existingPromotion.getStartTime(),
                    existingPromotion.getEndTime(),
                    newPromotion.getStartTime(),
                    newPromotion.getEndTime())) {
                throw new ApplicationException(ErrorCode.PROMOTION_CONFLICT);
            }
        }

        // Add the course to the new promotion
        newPromotion.getCourses().add(course);

        // Save the changes
        promotionRepository.save(newPromotion);
    }

    private boolean isTimeOverlapping(
            LocalDateTime start1, LocalDateTime end1, LocalDateTime start2, LocalDateTime end2) {
        return !(end1.isEqual(start2) || end2.isEqual(start1)) // Exclude boundary overlap
                && (start1.isBefore(end2) && start2.isBefore(end1));
    }

    @Override
    @Transactional
    public void removeCourseFromPromotion(Long promotionId, Long courseId) {
        Promotion promotion = promotionRepository
                .findById(promotionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.PROMOTION_NOT_FOUND, ""));

        // Fetch the course
        Course course = courseService
                .findEntityById(courseId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, ""));

        // Remove the course from the promotion's list of courses
        promotion.getCourses().remove(course);

        // Save the promotion
        promotionRepository.save(promotion);
    }

    @Override
    public void deletePromotion(Long promotionId) {
        Promotion promotion = promotionRepository
                .findById(promotionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.PROMOTION_NOT_FOUND, ""));
        if (promotion.getCourses().size() > 0) {
            throw new ApplicationException(ErrorCode.PROMOTION_HAS_COURSES);
        }
        promotionRepository.deleteById(promotionId);
    }

    @Override
    public PageResponse<PromotionVM> getPageablePromotions(int pageNum, int pageSize) {
        List<PromotionVM> promotionVMS = new ArrayList<>();
        Pageable pageable = PageRequest.of(pageNum, pageSize);

        Page<Promotion> promotionPage = promotionRepository.findAll(pageable);
        List<Promotion> promotions = promotionPage.getContent();
        for (Promotion promotion : promotions) {
            promotionVMS.add(PromotionVM.fromModel(promotion));
        }
        return new PageResponse<>(
                pageNum, pageSize, promotionPage.getTotalPages(), promotionPage.getTotalElements(), promotionVMS);
    }
}
