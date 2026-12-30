package com.team.edumarket.controller;

import com.team.edumarket.dto.LandingPageRequest;
import com.team.edumarket.dto.LandingPageResponse;
import com.team.edumarket.dto.LandingPageSummary;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.LandingPageService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for Feature 8 (Dynamic Landing Page Builder).
 * Role authorization is enforced by Spring Security (ADMIN or INSTRUCTOR), and ownership is enforced
 * using the authenticated JWT principal (spoofable X-User-Role headers were removed in Phase 1).
 */
@RestController
@RequestMapping("/api")
public class LandingPageController {

    private final LandingPageService service;

    public LandingPageController(LandingPageService service) {
        this.service = service;
    }

    @GetMapping("/landing-pages")
    public List<LandingPageSummary> list(Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        List<LandingPageSummary> all = service.listAll();
        if (SecurityUtils.isAdmin(claims)) {
            return all;
        }
        return all.stream()
                .filter(page -> claims.userId().equals(page.instructorId()))
                .toList();
    }

    @GetMapping("/landing-pages/{id}")
    public LandingPageResponse get(@PathVariable("id") Long id, Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        LandingPageResponse page = service.getById(id);
        SecurityUtils.requireSelfOrAdmin(claims, page.instructorId());
        return page;
    }

    @PostMapping("/landing-pages")
    @ResponseStatus(HttpStatus.CREATED)
    public LandingPageResponse create(
            @RequestBody LandingPageRequest request,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        LandingPageRequest scoped = scopeInstructorRequest(request, claims);
        return service.create(scoped);
    }

    @PutMapping("/landing-pages/{id}")
    public LandingPageResponse update(
            @PathVariable("id") Long id,
            @RequestBody LandingPageRequest request,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        LandingPageResponse existing = service.getById(id);
        SecurityUtils.requireSelfOrAdmin(claims, existing.instructorId());
        LandingPageRequest scoped = scopeInstructorRequest(request, claims);
        return service.update(id, scoped);
    }

    @DeleteMapping("/landing-pages/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id, Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        LandingPageResponse existing = service.getById(id);
        SecurityUtils.requireSelfOrAdmin(claims, existing.instructorId());
        service.delete(id);
    }

    @GetMapping("/public/landing-pages/{slug}")
    public LandingPageResponse getPublic(@PathVariable("slug") String slug) {
        return service.getBySlug(slug);
    }

    private LandingPageRequest scopeInstructorRequest(LandingPageRequest request, TokenClaims claims) {
        if (request == null || SecurityUtils.isAdmin(claims)) {
            return request;
        }
        if (request.instructorId() != null) {
            SecurityUtils.requireSelf(claims, request.instructorId());
        }
        return new LandingPageRequest(
                request.title(),
                request.slug(),
                request.courseId(),
                claims.userId(),
                request.blocks()
        );
    }
}
