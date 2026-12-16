package com.team.edumarket.security;

import com.team.edumarket.security.TokenService.TokenClaims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

@Component
public class WorkspaceAccessInterceptor implements HandlerInterceptor {

    @Override
    @SuppressWarnings("unchecked")
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) throws Exception {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/workspaces/")) {
            return true;
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof TokenClaims claims)) {
            response.sendError(HttpStatus.UNAUTHORIZED.value(), "Authentication required");
            return false;
        }

        if ("ADMIN".equalsIgnoreCase(claims.role())) {
            return true;
        }

        Map<String, String> pathVars =
                (Map<String, String>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (pathVars != null && pathVars.containsKey("ownerUserId")) {
            String requestedOwnerId = pathVars.get("ownerUserId");
            if (!String.valueOf(claims.userId()).equals(requestedOwnerId)) {
                response.sendError(
                        HttpStatus.FORBIDDEN.value(),
                        "Workspace isolation violation: cannot access another user's workspace"
                );
                return false;
            }
        }

        return true;
    }
}
