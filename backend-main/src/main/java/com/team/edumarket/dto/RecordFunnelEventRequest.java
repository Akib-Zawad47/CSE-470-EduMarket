package com.team.edumarket.dto;

public record RecordFunnelEventRequest(
        Long userId,
        Long courseId,
        String eventType
) {}
