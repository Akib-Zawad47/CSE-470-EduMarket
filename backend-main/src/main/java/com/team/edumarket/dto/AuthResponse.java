package com.team.edumarket.dto;

import java.util.List;

public record AuthResponse(
        String token,
        Long userId,
        String name,
        String email,
        String role,
        String workspacePath,
        List<String> permissions,
        String approvalStatus,
        String accountStatus,
        String message
) {
    public AuthResponse(
            String token,
            Long userId,
            String name,
            String email,
            String role,
            String workspacePath,
            List<String> permissions
    ) {
        this(token, userId, name, email, role, workspacePath, permissions, "APPROVED", "ACTIVE", null);
    }
}
