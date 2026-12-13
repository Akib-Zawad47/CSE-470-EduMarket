package com.edumarket.core.dto;

import java.math.BigDecimal;
import java.util.List;

public record CartPreviewResponse(
        Long studentId,
        String studentName,
        String studentEmail,
        Integer availableRewardPoints,
        boolean valid,
        List<String> validationErrors,
        List<String> warnings,
        List<CartLineItemDto> items,
        BigDecimal subtotal,
        BigDecimal promotionDiscount,
        Integer pointsRedeemed,
        BigDecimal pointsDiscount,
        BigDecimal finalTotal
) {}
