package com.team.edumarket.controller;

import com.team.edumarket.dto.InstructorPortfolio;
import com.team.edumarket.dto.InstructorProfile;
import com.team.edumarket.dto.UpdateProfileRequest;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.PortfolioService;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public read endpoints for Feature 5 instructor portfolios, and ownership-verified profile updates.
 */
@RestController
@RequestMapping("/api/public/instructors")
public class PortfolioController {

    private final PortfolioService service;

    public PortfolioController(PortfolioService service) {
        this.service = service;
    }

    /** GET /api/public/instructors?search=rahim */
    @GetMapping
    public List<InstructorProfile> list(@RequestParam(name = "search", required = false) String search) {
        return service.listInstructors(search);
    }

    /** GET /api/public/instructors/2 */
    @GetMapping("/{id}")
    public InstructorPortfolio portfolio(@PathVariable("id") long id) {
        return service.getPortfolio(id);
    }

    /** PUT /api/public/instructors/2 - Update own instructor profile (or Admin) */
    @PutMapping("/{id}")
    public InstructorProfile update(
            @PathVariable("id") long id,
            @RequestBody UpdateProfileRequest request,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        SecurityUtils.requireSelfOrAdmin(claims, id);
        return service.updateProfile(id, request);
    }
}
