package com.team.edumarket.controller;

import com.team.edumarket.model.Recommendation;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.RecommendationService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/recommendations")
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping("/student/{studentId}")
    public ResponseEntity<List<Recommendation>> getRecommendations(
            @PathVariable Long studentId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        SecurityUtils.requireSelf(claims, studentId);
        List<Recommendation> recommendations = recommendationService.getRecommendationsForStudent(claims.userId());
        return ResponseEntity.ok(recommendations);
    }
}
