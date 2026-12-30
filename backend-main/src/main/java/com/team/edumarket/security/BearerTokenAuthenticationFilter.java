package com.team.edumarket.security;

import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.RbacUserRepository;
import com.team.edumarket.security.TokenService.TokenClaims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Validates HS256 JWT tokens against the database on every request.
 * Rejects tokens belonging to deleted, suspended, deactivated, unapproved, or revoked (token_version mismatch) users.
 */
@Component
public class BearerTokenAuthenticationFilter extends OncePerRequestFilter {

    private final TokenService tokenService;
    private final RbacUserRepository rbacUserRepository;

    public BearerTokenAuthenticationFilter(TokenService tokenService, RbacUserRepository rbacUserRepository) {
        this.tokenService = tokenService;
        this.rbacUserRepository = rbacUserRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            TokenClaims parsed = tokenService.parseAndValidate(token);
            if (parsed != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                RbacUser user = rbacUserRepository.findById(parsed.userId()).orElse(null);
                if (user != null
                        && user.isAccessAllowed()
                        && user.getTokenVersion() == parsed.tokenVersion()) {
                    String liveRole = user.getRole().toUpperCase(Locale.ROOT);
                    TokenClaims liveClaims = new TokenClaims(
                            user.getUserId(),
                            user.getEmail(),
                            liveRole,
                            user.getTokenVersion(),
                            parsed.expiresAtEpochSecond()
                    );
                    List<SimpleGrantedAuthority> authorities = List.of(
                            new SimpleGrantedAuthority("ROLE_" + liveRole)
                    );
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(liveClaims, null, authorities);
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
