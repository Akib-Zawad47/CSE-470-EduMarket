package com.team.edumarket.dto;

import java.time.LocalDateTime;

public record DirectMessageDTO(
        Long messageId,
        Long threadId,
        Long senderId,
        String senderName,
        String senderRole,
        String content,
        LocalDateTime sentAt,
        boolean isRead
) {}
