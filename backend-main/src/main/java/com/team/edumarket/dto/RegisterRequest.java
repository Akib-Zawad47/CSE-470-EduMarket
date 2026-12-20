package com.team.edumarket.dto;

public record RegisterRequest(
        String name,
        String email,
        String password,
        String phone,
        String role,
        String major,
        String level,
        String bio,
        String referralCode
) {}
