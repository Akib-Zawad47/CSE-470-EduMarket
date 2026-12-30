package com.team.edumarket.controller;

import com.team.edumarket.dto.CampaignPerformanceDto;
import com.team.edumarket.dto.CreateCampaignRequest;
import com.team.edumarket.dto.LogAdMetricsRequest;
import com.team.edumarket.repository.AnalyticsRepository;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/analytics/campaigns")
public class AdAnalyticsController {

    private static final Set<String> VALID_OBJECTIVES = Set.of(
            "CONVERSIONS", "TRAFFIC", "BRAND_AWARENESS", "ENGAGEMENT"
    );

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
    public ResponseEntity<List<CampaignPerformanceDto>> createCampaign(
            @RequestBody CreateCampaignRequest body,
            Authentication authentication
    ) {
        if (body == null || body.campaignName() == null || body.campaignName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "campaignName is required.");
        }
        String name = body.campaignName().trim();
        if (name.length() > 150) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "campaignName must be 150 characters or fewer.");
        }
        if (body.budget() == null || body.budget().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "budget must be greater than 0.");
        }

        String objective = (body.objective() == null || body.objective().isBlank())
                ? "CONVERSIONS"
                : body.objective().trim().toUpperCase(Locale.ROOT);
        if (!VALID_OBJECTIVES.contains(objective)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unsupported campaign objective. Allowed: " + VALID_OBJECTIVES);
        }

        BigDecimal budget = body.budget().setScale(2, RoundingMode.HALF_UP);
        Long actorUserId = null;
        Long adminId = null;
        if (authentication != null) {
            TokenClaims claims = SecurityUtils.requireClaims(authentication);
            actorUserId = claims.userId();
            if (SecurityUtils.isAdmin(claims)) {
                adminId = claims.userId();
            }
        }
        if (adminId == null) {
            List<Long> admins = jdbcTemplate.query(
                    "SELECT user_id FROM admins ORDER BY user_id ASC LIMIT 1",
                    (rs, rowNum) -> rs.getLong("user_id")
            );
            if (admins.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No administrator account exists to own the campaign.");
            }
            adminId = admins.get(0);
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
                "INSERT INTO campaign_audit_logs (campaign_id, user_id, action, description) VALUES (?, ?, ?, ?)",
                newId,
                actorUserId != null ? actorUserId : adminId,
                "CAMPAIGN_CREATED",
                String.format(Locale.US, "Created campaign '%s' with budget BDT %.2f", name, budget.doubleValue())
        );

        return ResponseEntity.ok(analyticsRepository.findAllCampaignPerformance());
    }

    @PostMapping("/{campaignId}/metrics")
    public ResponseEntity<List<CampaignPerformanceDto>> logAdMetrics(
            @PathVariable Long campaignId,
            @RequestBody LogAdMetricsRequest body,
            Authentication authentication
    ) {
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Metrics payload is required.");
        }
        if (body.impressions() == null || body.impressions() < 0
                || body.clicks() == null || body.clicks() < 0
                || body.conversions() == null || body.conversions() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "impressions, clicks, and conversions must be non-negative integers.");
        }
        if (body.adSpend() == null || body.adSpend().compareTo(BigDecimal.ZERO) < 0
                || body.revenue() == null || body.revenue().compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "adSpend and revenue must be non-negative amounts.");
        }

        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM campaigns WHERE campaign_id = ?", Integer.class, campaignId);
        if (exists == null || exists == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Campaign not found: " + campaignId);
        }

        BigDecimal spend = body.adSpend().setScale(2, RoundingMode.HALF_UP);
        BigDecimal revenue = body.revenue().setScale(2, RoundingMode.HALF_UP);
        Long actorUserId = authentication != null ? SecurityUtils.requireClaims(authentication).userId() : null;

        jdbcTemplate.update(
                """
                INSERT INTO ad_metrics (campaign_id, impressions, clicks, conversions, ad_spend, revenue)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                campaignId, body.impressions(), body.clicks(), body.conversions(), spend, revenue
        );

        jdbcTemplate.update(
                "INSERT INTO campaign_audit_logs (campaign_id, user_id, action, description) VALUES (?, ?, ?, ?)",
                campaignId, actorUserId, "METRICS_RECORDED",
                String.format(Locale.US, "Logged %d impressions, %d clicks, BDT %.2f spend, BDT %.2f revenue",
                        body.impressions(), body.clicks(), spend.doubleValue(), revenue.doubleValue())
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
