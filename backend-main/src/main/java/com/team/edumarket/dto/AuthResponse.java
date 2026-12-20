package com.team.edumarket.dto;

import java.util.List;

public record AuthResponse(
        String token,
        Long userId,
        String name,
        String email,
        String role,
        String workspacePath,
        List<String> permissions
) {}
