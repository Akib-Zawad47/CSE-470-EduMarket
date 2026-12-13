package com.edumarket.core.services;

import com.edumarket.core.dto.CartLineItemDto;
import com.edumarket.core.models.Course;
import com.edumarket.core.models.Promotion;
import com.edumarket.core.repositories.PromotionRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Evaluates dynamic course promotions (Early Bird, Coupon, Bundle, Time-Limited)
 * during cart preview and checkout.
 */
@Service
public class DiscountCalculationService {

    private final PromotionRepository promotionRepository;

    public DiscountCalculationService(PromotionRepository promotionRepository) {
        this.promotionRepository = promotionRepository;
    }

    public record DiscountEvaluation(
            List<CartLineItemDto> lines,
            BigDecimal subtotal,
            BigDecimal promotionDiscount,
            List<String> warnings
    ) {}

    public DiscountEvaluation evaluateCart(
            List<Course> courses,
            Set<Long> alreadyEnrolledCourseIds,
            String rawCouponCode
    ) {
        String couponCode = rawCouponCode == null ? "" : rawCouponCode.trim();
        LocalDate today = LocalDate.now();
        List<String> warnings = new ArrayList<>();
        List<CartLineItemDto> lines = new ArrayList<>();

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal promotionDiscount = BigDecimal.ZERO;
        boolean couponMatchedAnyCourse = false;

        for (Course course : courses) {
            Promotion best = findBestPromotion(course, courses.size(), couponCode, today);
            if (!couponCode.isEmpty() && best != null && couponCode.equalsIgnoreCase(best.getCouponCode())) {
                couponMatchedAnyCourse = true;
            }

            BigDecimal originalPrice = course.getPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal discount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            Long promotionId = null;
            String promotionType = null;
            String appliedCode = null;

            if (best != null) {
                discount = best.getDiscountValue().setScale(2, RoundingMode.HALF_UP).min(originalPrice);
                promotionId = best.getPromotionId();
                promotionType = best.getType();
                appliedCode = best.getCouponCode();
            }

            BigDecimal finalPrice = originalPrice.subtract(discount).setScale(2, RoundingMode.HALF_UP);
            boolean enrolled = alreadyEnrolledCourseIds.contains(course.getCourseId());

            lines.add(new CartLineItemDto(
                    course.getCourseId(),
                    course.getTitle(),
                    originalPrice,
                    discount,
                    finalPrice,
                    promotionId,
                    promotionType,
                    appliedCode,
                    enrolled
            ));

            subtotal = subtotal.add(originalPrice);
            promotionDiscount = promotionDiscount.add(discount);
        }

        if (!couponCode.isEmpty() && !couponMatchedAnyCourse) {
            warnings.add(diagnoseUnusedCoupon(couponCode, courses, today));
        }

        return new DiscountEvaluation(
                lines,
                subtotal.setScale(2, RoundingMode.HALF_UP),
                promotionDiscount.setScale(2, RoundingMode.HALF_UP),
                warnings
        );
    }

    private Promotion findBestPromotion(Course course, int cartSize, String couponCode, LocalDate today) {
        List<Promotion> candidates = promotionRepository.findActiveForCourse(course.getCourseId(), today);
        Promotion best = null;

        for (Promotion p : candidates) {
            boolean codeMatches = !couponCode.isEmpty() && couponCode.equalsIgnoreCase(p.getCouponCode());
            boolean qualifies = switch (p.getType()) {
                case Promotion.TYPE_EARLY_BIRD -> true;
                case Promotion.TYPE_COUPON, Promotion.TYPE_TIME_LIMITED -> codeMatches;
                case Promotion.TYPE_BUNDLE -> codeMatches && cartSize >= 2;
                default -> false;
            };

            if (qualifies && (best == null || p.getDiscountValue().compareTo(best.getDiscountValue()) > 0)) {
                best = p;
            }
        }
        return best;
    }

    private String diagnoseUnusedCoupon(String couponCode, List<Course> courses, LocalDate today) {
        Optional<Promotion> found = promotionRepository.findByCouponCodeIgnoreCase(couponCode);
        if (found.isEmpty()) {
            return "Coupon code '" + couponCode + "' was not found.";
        }
        Promotion promo = found.get();
        if (!Promotion.STATUS_ACTIVE.equals(promo.getStatus())) {
            return "Coupon '" + promo.getCouponCode() + "' is currently " + promo.getStatus().toLowerCase() + ".";
        }
        if (today.isBefore(promo.getStartDate()) || today.isAfter(promo.getExpiryDate())) {
            return "Coupon '" + promo.getCouponCode() + "' is outside its valid date window ("
                    + promo.getStartDate() + " to " + promo.getExpiryDate() + ").";
        }
        boolean courseInCart = courses.stream().anyMatch(c -> c.getCourseId().equals(promo.getCourseId()));
        if (!courseInCart) {
            return "Coupon '" + promo.getCouponCode() + "' does not apply to the courses in your cart.";
        }
        if (Promotion.TYPE_BUNDLE.equals(promo.getType()) && courses.size() < 2) {
            return "Bundle coupon '" + promo.getCouponCode() + "' requires at least 2 courses in the cart.";
        }
        return "Another automatic promotion already gives an equal or greater discount than '" + promo.getCouponCode() + "'.";
    }
}
