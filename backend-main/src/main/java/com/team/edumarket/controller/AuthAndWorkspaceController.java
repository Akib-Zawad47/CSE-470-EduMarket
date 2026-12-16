package com.team.edumarket.controller;

import com.team.edumarket.dto.*;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.RbacAuthService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class AuthAndWorkspaceController {

    private final RbacAuthService rbacAuthService;

    public AuthAndWorkspaceController(RbacAuthService rbacAuthService) {
        this.rbacAuthService = rbacAuthService;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@RequestBody RegisterRequest request) {
        return rbacAuthService.register(request);
    }

    @PostMapping("/auth/login")
    public AuthResponse login(@RequestBody LoginRequest request) {
        return rbacAuthService.login(request);
    }

    @GetMapping("/auth/me")
    public UserProfileDTO me(Authentication authentication) {
        TokenClaims claims = requireClaims(authentication);
        return rbacAuthService.getProfile(claims.userId());
    }

    @GetMapping("/workspaces/summary")
    public WorkspaceSummaryDTO currentWorkspace(Authentication authentication) {
        TokenClaims claims = requireClaims(authentication);
        return rbacAuthService.getWorkspaceSummary(claims.userId(), claims.role());
    }

    @GetMapping("/workspaces/admin/{ownerUserId}/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public WorkspaceSummaryDTO adminWorkspace(@PathVariable Long ownerUserId, Authentication authentication) {
        TokenClaims claims = requireClaims(authentication);
        return rbacAuthService.getWorkspaceSummary(claims.userId(), claims.role());
    }

    @GetMapping("/workspaces/instructor/{ownerUserId}/overview")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public WorkspaceSummaryDTO instructorWorkspace(@PathVariable Long ownerUserId, Authentication authentication) {
        TokenClaims claims = requireClaims(authentication);
        return rbacAuthService.getWorkspaceSummary(claims.userId(), claims.role());
    }

    @GetMapping("/workspaces/student/{ownerUserId}/overview")
    @PreAuthorize("hasRole('STUDENT')")
    public WorkspaceSummaryDTO studentWorkspace(@PathVariable Long ownerUserId, Authentication authentication) {
        TokenClaims claims = requireClaims(authentication);
        return rbacAuthService.getWorkspaceSummary(claims.userId(), claims.role());
    }

    @GetMapping("/workspaces/affiliate/{ownerUserId}/overview")
    @PreAuthorize("hasRole('AFFILIATE')")
    public WorkspaceSummaryDTO affiliateWorkspace(@PathVariable Long ownerUserId, Authentication authentication) {
        TokenClaims claims = requireClaims(authentication);
        return rbacAuthService.getWorkspaceSummary(claims.userId(), claims.role());
    }

    private TokenClaims requireClaims(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof TokenClaims claims)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing or invalid token.");
        }
        return claims;
    }
}
