package com.team.edumarket.dto;

import java.time.LocalDateTime;
import java.util.List;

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

public record LoginRequest(
        String email,
        String password
) {}

public record AuthResponse(
        String token,
        Long userId,
        String name,
        String email,
        String role,
        String workspacePath,
        List<String> permissions
) {}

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

public record WorkspaceSummaryDTO(
        Long userId,
        String name,
        String role,
        String workspaceTitle,
        String workspacePath,
        List<String> allowedModules,
        List<String> restrictedModules
) {}
