package com.team.edumarket.dto;

public record SendMessageRequest(
        Long senderId,
        String content
) {}
