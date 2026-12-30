package com.team.edumarket.controller;

import com.team.edumarket.dto.AffiliateDashboardResponse;
import com.team.edumarket.dto.AffiliateSummaryDto;
import com.team.edumarket.model.AffiliateClick;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.AffiliateTrackingService;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/affiliates")
public class AffiliateController {

    private final AffiliateTrackingService affiliateTrackingService;

    public AffiliateController(AffiliateTrackingService affiliateTrackingService) {
        this.affiliateTrackingService = affiliateTrackingService;
    }

    @GetMapping
    public List<AffiliateSummaryDto> listAll(Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        List<AffiliateSummaryDto> all = affiliateTrackingService.listAllAffiliates();
        if (SecurityUtils.isAdmin(claims)) {
            return all;
        }
        return all.stream()
                .filter(aff -> claims.userId().equals(aff.getUserId()))
                .toList();
    }

    @GetMapping("/{affiliateId}/dashboard")
    public AffiliateDashboardResponse dashboard(
            @PathVariable Long affiliateId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        SecurityUtils.requireSelfOrAdmin(claims, affiliateId);
        return affiliateTrackingService.getDashboard(affiliateId);
    }

    @PostMapping("/track-click")
    public AffiliateClick trackClick(@RequestParam String referralCode,
                                     @RequestParam Long courseId,
                                     @RequestParam(required = false) String source) {
        return affiliateTrackingService.trackClick(referralCode, courseId, source);
    }

    @PostMapping("/attribute")
    public AffiliateClick attribute(@RequestParam Long clickId,
                                    @RequestParam Long enrollmentId) {
        return affiliateTrackingService.attributeEnrollment(clickId, enrollmentId);
    }

    @PatchMapping("/{affiliateId}/status")
    public AffiliateSummaryDto updateStatus(@PathVariable Long affiliateId,
                                            @RequestParam String status) {
        return affiliateTrackingService.updateStatus(affiliateId, status);
    }
}
