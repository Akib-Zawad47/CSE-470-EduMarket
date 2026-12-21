package com.edumarket.core.dto;

import java.math.BigDecimal;

public record PaymentIntentResponse(
        boolean success,
        String intentId,
        String clientSecret,
        String provider,
        String status,
        BigDecimal amount,
        String currency,
        String gatewayUrl,
        long latencyMs,
        String message
) {}
