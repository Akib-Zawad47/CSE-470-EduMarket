package com.edumarket.core.dto;

import java.util.List;

public record StudentSummaryDto(
        Long userId,
        String name,
        String email,
        String major,
        String level,
        Integer rewardPoints,
        List<Long> enrolledCourseIds
) {}
