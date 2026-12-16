package com.team.edumarket.dto;

import java.util.Map;

public record LeadScoringConfigDTO(
        Map<String, Integer> eventWeights,
        Map<String, Integer> stageBonuses,
        int landingPageBonus,
        int targetCourseBonus,
        int hotThreshold,
        int warmThreshold
) {}
