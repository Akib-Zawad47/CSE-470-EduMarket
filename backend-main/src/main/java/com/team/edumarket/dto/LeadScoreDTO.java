package com.team.edumarket.dto;

import java.time.LocalDateTime;
import java.util.Map;

public record LeadScoreDTO(
        Long leadId,
        String name,
        String email,
        String phone,
        String stage,
        Long pageId,
        String landingPageTitle,
        Long targetCourseId,
        int score,
        String priorityTier,
        int rank,
        long totalSignals,
        Map<String, Long> signalCounts,
        LocalDateTime createdAt
) {}
