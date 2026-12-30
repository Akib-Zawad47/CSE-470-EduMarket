package com.team.edumarket.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RefundResponseDto(
        Long refundId,
        Long paymentId,
        Long enrollmentId,
        Long studentId,
        BigDecimal refundedAmount,
        int restoredRewardPoints,
        int reversedCommissionsCount,
        String status,
        String reason,
        Long processedBy,
        LocalDateTime processedAt
) {}
