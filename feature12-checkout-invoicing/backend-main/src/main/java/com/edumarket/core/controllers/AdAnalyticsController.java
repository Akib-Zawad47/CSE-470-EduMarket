package com.edumarket.core.controllers;

import com.edumarket.core.models.CampaignPerformanceDto;
import com.edumarket.core.repositories.AnalyticsRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/analytics/campaigns")
@CrossOrigin(origins = "http://localhost:5173")
public class AdAnalyticsController {

    private final AnalyticsRepository analyticsRepository;

    public AdAnalyticsController(AnalyticsRepository analyticsRepository) {
        this.analyticsRepository = analyticsRepository;
    }

    @GetMapping
    public ResponseEntity<List<CampaignPerformanceDto>> getAllCampaignMetrics() {
        return ResponseEntity.ok(analyticsRepository.findAllCampaignPerformance());
    }
}