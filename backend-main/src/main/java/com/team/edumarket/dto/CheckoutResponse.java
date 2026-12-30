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
        String intentId,
        String gatewayPageUrl
) {
    public CheckoutResponse(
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
    ) {
        this(
                success,
                paymentStatus,
                transactionRef,
                message,
                maskedPaymentSource,
                subtotal,
                promotionDiscount,
                pointsRedeemed,
                pointsDiscount,
                totalPaid,
                remainingRewardPoints,
                validationErrors,
                invoices,
                gatewayProvider,
                intentId,
                null
        );
    }
}
