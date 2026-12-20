package com.team.edumarket.dto;

import java.util.List;

public record WorkspaceSummaryDTO(
        Long userId,
        String name,
        String role,
        String workspaceTitle,
        String workspacePath,
        List<String> allowedModules,
        List<String> restrictedModules
) {}
