package com.team.edumarket.dto;

import java.math.BigDecimal;

public record CartLineItemDto(
        Long courseId,
        String title,
        BigDecimal originalPrice,
        BigDecimal discountAmount,
        BigDecimal finalPrice,
        Long promotionId,
        String promotionType,
        String couponCode,
        boolean alreadyEnrolled
) {}
