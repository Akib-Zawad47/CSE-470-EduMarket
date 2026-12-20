package com.edumarket.core.controllers;

import com.edumarket.core.dto.AffiliateDashboardResponse;
import com.edumarket.core.dto.AffiliateSummaryDto;
import com.edumarket.core.models.AffiliateClick;
import com.edumarket.core.services.AffiliateTrackingService;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/affiliates")
@CrossOrigin(origins = "http://localhost:5173")
public class AffiliateController {

    private final AffiliateTrackingService affiliateTrackingService;

    public AffiliateController(AffiliateTrackingService affiliateTrackingService) {
        this.affiliateTrackingService = affiliateTrackingService;
    }

    @GetMapping
    public List<AffiliateSummaryDto> listAll() {
        return affiliateTrackingService.listAllAffiliates();
    }

    @GetMapping("/{affiliateId}/dashboard")
    public AffiliateDashboardResponse dashboard(@PathVariable Long affiliateId) {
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
