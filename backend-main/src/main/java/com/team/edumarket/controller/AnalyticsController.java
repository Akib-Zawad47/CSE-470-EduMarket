package com.team.edumarket.controller;

import com.team.edumarket.dto.CourseOptionDto;
import com.team.edumarket.dto.RecordFunnelEventRequest;
import com.team.edumarket.dto.TrendingCourseDto;
import com.team.edumarket.model.FunnelEvent;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.AnalyticsService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/courses")
    public ResponseEntity<List<CourseOptionDto>> getAllCourses() {
        return ResponseEntity.ok(analyticsService.getAllCourses());
    }

    @GetMapping("/trending")
    public ResponseEntity<List<TrendingCourseDto>> getTrendingCourses() {
        return ResponseEntity.ok(analyticsService.getTrendingCourses());
    }

    @GetMapping("/funnel/{courseId}")
    public ResponseEntity<?> getCourseFunnel(@PathVariable Long courseId) {
        return ResponseEntity.ok(analyticsService.getCourseDropOffInsights(courseId));
    }

    @PostMapping("/events")
    public ResponseEntity<FunnelEvent> recordEvent(
            @RequestBody RecordFunnelEventRequest payload,
            Authentication authentication
    ) {
        if (payload == null || payload.courseId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "courseId is required.");
        }
        if (payload.eventType() == null || payload.eventType().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "eventType is required.");
        }
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        Long effectiveUserId = SecurityUtils.isAdmin(claims) && payload.userId() != null
                ? payload.userId()
                : claims.userId();
        FunnelEvent saved = analyticsService.recordFunnelEvent(effectiveUserId, payload.courseId(), payload.eventType());
        return ResponseEntity.ok(saved);
    }
}
