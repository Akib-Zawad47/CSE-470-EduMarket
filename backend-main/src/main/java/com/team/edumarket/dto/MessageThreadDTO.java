package com.team.edumarket.dto;

import java.time.LocalDateTime;

public record MessageThreadDTO(
        Long threadId,
        Long otherUserId,
        String otherUserName,
        String otherUserRole,
        String lastMessage,
        LocalDateTime lastMessageAt,
        long unreadCount,
        LocalDateTime createdAt
) {}
