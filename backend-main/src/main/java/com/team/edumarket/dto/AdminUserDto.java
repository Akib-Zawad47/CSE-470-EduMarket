package com.team.edumarket.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AdminUserDto(
        Long userId,
        String name,
        String email,
        String phone,
        String role,
        String approvalStatus,
        String accountStatus,
        Long approvedBy,
        String approvedByName,
        LocalDateTime approvedAt,
        String rejectionReason,
        String statusReason,
        Long statusUpdatedBy,
        LocalDateTime statusUpdatedAt,
        LocalDateTime deletedAt,
        LocalDateTime createdAt,
        String major,
        String level,
        Integer rewardPoints,
        String bio,
        BigDecimal avgRating,
        String referralCode,
        String affiliateStatus,
        long enrollmentCount,
        long courseCount
) {}
