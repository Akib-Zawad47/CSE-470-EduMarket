package com.team.edumarket.dto;

import java.math.BigDecimal;
import java.util.List;

public record CheckoutResponse(
        boolean success,
        String paymentStatus,
        String transactionRef,
        String message,
        String maskedPaymentSource,
        BigDecimal subtotal,
        BigDecimal promotionDiscount,
        Integer pointsRedeemed,
        BigDecimal pointsDiscount,
        BigDecimal totalPaid,
        Integer remainingRewardPoints,
        List<String> validationErrors,
        List<InvoiceSummaryDto> invoices,
        String gatewayProvider,
        String intentId
) {}
