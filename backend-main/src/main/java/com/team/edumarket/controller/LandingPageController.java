package com.team.edumarket.controller;

import com.team.edumarket.dto.LandingPageRequest;
import com.team.edumarket.dto.LandingPageResponse;
import com.team.edumarket.dto.LandingPageSummary;
import com.team.edumarket.service.LandingPageService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * REST endpoints for Feature 8 (Dynamic Landing Page Builder).
 *
 *   Builder (restricted to INSTRUCTOR, AFFILIATE, and ADMIN when X-User-Role is provided):
 *     GET    /api/landing-pages          list all pages
 *     GET    /api/landing-pages/{id}     one page with its blocks
 *     POST   /api/landing-pages          create a page
 *     PUT    /api/landing-pages/{id}     save changes
 *     DELETE /api/landing-pages/{id}     delete a page
 *
 *   Public (anyone can open a published page by its slug):
 *     GET    /api/public/landing-pages/{slug}
 */
@RestController
@RequestMapping("/api")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:3000"})
public class LandingPageController {

    private static final Set<String> ALLOWED_BUILDER_ROLES = Set.of("INSTRUCTOR", "AFFILIATE", "ADMIN");

    private final LandingPageService service;

    public LandingPageController(LandingPageService service) {
        this.service = service;
    }

    private void enforceBuilderRole(String userRole) {
        if (userRole == null || userRole.isBlank()) {
            return;
        }
        String normalized = userRole.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_BUILDER_ROLES.contains(normalized)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Feature 8 (Landing Page Builder) is restricted to Instructors, Affiliates, and Admins only."
            );
        }
    }

    @GetMapping("/landing-pages")
    public List<LandingPageSummary> list(@RequestHeader(value = "X-User-Role", required = false) String userRole) {
        enforceBuilderRole(userRole);
        return service.listAll();
    }

    @GetMapping("/landing-pages/{id}")
    public LandingPageResponse get(
            @PathVariable("id") Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        enforceBuilderRole(userRole);
        return service.getById(id);
    }

    @PostMapping("/landing-pages")
    @ResponseStatus(HttpStatus.CREATED)
    public LandingPageResponse create(
            @RequestBody LandingPageRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        enforceBuilderRole(userRole);
        return service.create(request);
    }

    @PutMapping("/landing-pages/{id}")
    public LandingPageResponse update(
            @PathVariable("id") Long id,
            @RequestBody LandingPageRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        enforceBuilderRole(userRole);
        return service.update(id, request);
    }

    @DeleteMapping("/landing-pages/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @PathVariable("id") Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        enforceBuilderRole(userRole);
        service.delete(id);
    }

    @GetMapping("/public/landing-pages/{slug}")
    public LandingPageResponse getPublic(@PathVariable("slug") String slug) {
        return service.getBySlug(slug);
    }
}
