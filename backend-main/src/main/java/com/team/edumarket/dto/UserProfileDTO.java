package com.team.edumarket.dto;

import java.time.LocalDateTime;
import java.util.List;

public record UserProfileDTO(
        Long userId,
        String name,
        String email,
        String phone,
        String role,
        String workspacePath,
        List<String> permissions,
        LocalDateTime createdAt
) {}
