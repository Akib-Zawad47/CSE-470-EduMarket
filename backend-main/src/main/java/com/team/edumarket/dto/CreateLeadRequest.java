package com.team.edumarket.dto;

public record CreateLeadRequest(
        Long pageId,
        String name,
        String email,
        String phone,
        String stage
) {}
