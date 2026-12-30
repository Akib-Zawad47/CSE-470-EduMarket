package com.team.edumarket.security;

import com.team.edumarket.security.TokenService.TokenClaims;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static TokenClaims requireClaims(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof TokenClaims claims)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }
        return claims;
    }

    public static boolean isAdmin(TokenClaims claims) {
        return claims != null && "ADMIN".equalsIgnoreCase(claims.role());
    }

    public static boolean isStudent(TokenClaims claims) {
        return claims != null && "STUDENT".equalsIgnoreCase(claims.role());
    }

    public static void requireSelf(TokenClaims claims, Long targetUserId) {
        if (claims == null || targetUserId == null || !claims.userId().equals(targetUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only access your own resources.");
        }
    }

    public static void requireSelfOrAdmin(TokenClaims claims, Long targetUserId) {
        if (claims == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }
        if (isAdmin(claims)) {
            return;
        }
        if (targetUserId == null || !claims.userId().equals(targetUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied for the requested user resource.");
        }
    }
}
