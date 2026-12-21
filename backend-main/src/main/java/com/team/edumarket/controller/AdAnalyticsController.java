package com.team.edumarket.controller;

import com.team.edumarket.dto.CampaignPerformanceDto;
import com.team.edumarket.repository.AnalyticsRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/analytics/campaigns")
@CrossOrigin(origins = "http://localhost:5173")
public class AdAnalyticsController {

    private final AnalyticsRepository analyticsRepository;
    private final JdbcTemplate jdbcTemplate;

    public AdAnalyticsController(AnalyticsRepository analyticsRepository, JdbcTemplate jdbcTemplate) {
        this.analyticsRepository = analyticsRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public ResponseEntity<List<CampaignPerformanceDto>> getAllCampaignMetrics() {
        return ResponseEntity.ok(analyticsRepository.findAllCampaignPerformance());
    }

    @PostMapping
    public ResponseEntity<List<CampaignPerformanceDto>> createCampaign(@RequestBody Map<String, Object> body) {
        String name = body.get("campaignName").toString();
        String objective = body.getOrDefault("objective", "CONVERSIONS").toString();
        double budget = Double.parseDouble(body.get("budget").toString());

        Long adminId;
        if (body.get("adminId") != null && !body.get("adminId").toString().isBlank()) {
            adminId = Long.parseLong(body.get("adminId").toString());
        } else {
            List<Long> admins = jdbcTemplate.query(
                    "SELECT user_id FROM admins ORDER BY user_id ASC LIMIT 1",
                    (rs, rowNum) -> rs.getLong("user_id")
            );
            adminId = admins.isEmpty() ? 1L : admins.get(0);
        }

        Long newId = jdbcTemplate.queryForObject(
                """
                INSERT INTO campaigns (admin_id, campaign_name, objective, budget, start_date, end_date)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING campaign_id
                """,
                Long.class,
                adminId, name, objective, budget, Date.valueOf(LocalDate.now()), Date.valueOf(LocalDate.now().plusDays(30))
        );

        jdbcTemplate.update(
                "INSERT INTO campaign_audit_logs (campaign_id, action, description) VALUES (?, ?, ?)",
                newId, "CAMPAIGN_CREATED", "Created campaign '" + name + "' with budget $" + budget
        );

        return ResponseEntity.ok(analyticsRepository.findAllCampaignPerformance());
    }

    @PostMapping("/{campaignId}/metrics")
    public ResponseEntity<List<CampaignPerformanceDto>> logAdMetrics(
            @PathVariable Long campaignId,
            @RequestBody Map<String, Object> body) {
        long impressions = Long.parseLong(body.get("impressions").toString());
        long clicks = Long.parseLong(body.get("clicks").toString());
        long conversions = Long.parseLong(body.get("conversions").toString());
        double spend = Double.parseDouble(body.get("adSpend").toString());
        double revenue = Double.parseDouble(body.get("revenue").toString());

        jdbcTemplate.update(
                """
                INSERT INTO ad_metrics (campaign_id, impressions, clicks, conversions, ad_spend, revenue)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                campaignId, impressions, clicks, conversions, spend, revenue
        );

        jdbcTemplate.update(
                "INSERT INTO campaign_audit_logs (campaign_id, action, description) VALUES (?, ?, ?)",
                campaignId, "METRICS_RECORDED",
                String.format("Logged %d impressions, %d clicks, $%.2f spend, $%.2f revenue",
                        impressions, clicks, spend, revenue)
        );

        return ResponseEntity.ok(analyticsRepository.findAllCampaignPerformance());
    }

    @DeleteMapping("/{campaignId}")
    public ResponseEntity<List<CampaignPerformanceDto>> deleteCampaign(@PathVariable Long campaignId) {
        int deleted = jdbcTemplate.update(
                "DELETE FROM campaigns WHERE campaign_id = ?",
                campaignId
        );
        if (deleted == 0) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(analyticsRepository.findAllCampaignPerformance());
    }
}
