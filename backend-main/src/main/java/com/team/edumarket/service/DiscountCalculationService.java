package com.team.edumarket.service;

import com.team.edumarket.dto.CartLineItemDto;
import com.team.edumarket.dto.CourseDiscountResult;
import com.team.edumarket.dto.PriceBreakdown;
import com.team.edumarket.model.Course;
import com.team.edumarket.repository.CourseRepository;
import com.team.edumarket.repository.PromotionRepository;
import com.team.edumarket.service.CheckoutDiscountService.DiscountEvaluation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Pricing calculator that delegates directly to {@link CheckoutDiscountService}
 * so /pricing and /checkout share a single source of truth for trimming,
 * promotion qualification, and 2-decimal HALF_UP rounding.
 */
@Service
public class DiscountCalculationService {

    private final CourseRepository courseRepository;
    private final CheckoutDiscountService checkoutDiscountService;

    @Autowired
    public DiscountCalculationService(
            CourseRepository courseRepository,
            CheckoutDiscountService checkoutDiscountService
    ) {
        this.courseRepository = courseRepository;
        this.checkoutDiscountService = checkoutDiscountService;
    }

    public DiscountCalculationService(
            CourseRepository courseRepository,
            PromotionRepository promotionRepository
    ) {
        this(courseRepository, new CheckoutDiscountService(promotionRepository));
    }

    public PriceBreakdown calculate(Long studentId, List<Long> courseIds, String couponCode) {
        List<Long> uniqueIds = courseIds == null
                ? List.of()
                : courseIds.stream().filter(Objects::nonNull).distinct().toList();
        if (uniqueIds.isEmpty()) {
            throw new IllegalArgumentException("At least one course must be selected.");
        }

        Map<Long, Course> loadedById = courseRepository.findAllById(uniqueIds).stream()
                .collect(Collectors.toMap(Course::getCourseId, c -> c));

        List<Course> orderedCourses = new ArrayList<>();
        for (Long id : uniqueIds) {
            Course course = loadedById.get(id);
            if (course == null || !course.isPubliclyVisible()) {
                throw new IllegalArgumentException("One or more selected courses are not approved or available for purchase.");
            }
            orderedCourses.add(course);
        }

        DiscountEvaluation evaluation = checkoutDiscountService.evaluateCart(orderedCourses, Set.of(), couponCode);

        PriceBreakdown breakdown = new PriceBreakdown();
        for (CartLineItemDto line : evaluation.lines()) {
            breakdown.addLine(new CourseDiscountResult(
                    line.courseId(),
                    line.title(),
                    line.originalPrice(),
                    line.discountAmount(),
                    line.finalPrice(),
                    line.promotionId(),
                    line.promotionType(),
                    line.couponCode()
            ));
        }
        return breakdown;
    }
}
