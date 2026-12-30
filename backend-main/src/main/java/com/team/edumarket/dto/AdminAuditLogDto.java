package com.team.edumarket.dto;

import java.time.LocalDateTime;

public record AdminAuditLogDto(
        Long auditId,
        Long adminUserId,
        String adminName,
        String adminEmail,
        String action,
        String targetType,
        Long targetId,
        String previousState,
        String newState,
        String reason,
        LocalDateTime createdAt
) {}
