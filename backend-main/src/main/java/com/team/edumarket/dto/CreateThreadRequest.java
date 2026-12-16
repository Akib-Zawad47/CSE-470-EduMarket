package com.team.edumarket.dto;

public record CreateThreadRequest(
        Long startedByUserId,
        Long recipientUserId,
        String initialMessage
) {}
