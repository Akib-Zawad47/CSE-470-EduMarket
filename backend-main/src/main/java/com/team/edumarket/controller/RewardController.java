package com.team.edumarket.controller;

import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.RewardService;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rewards")
public class RewardController {

    private final RewardService rewardService;

    public RewardController(RewardService rewardService) {
        this.rewardService = rewardService;
    }

    @GetMapping("/balance")
    public Map<String, Object> balance(@RequestParam(required = false) Long studentId, Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (studentId != null) {
            SecurityUtils.requireSelf(claims, studentId);
        }
        return Map.of("studentId", claims.userId(), "rewardPoints", rewardService.getBalance(claims.userId()));
    }

    @PostMapping("/redeem")
    public Map<String, Object> redeem(
            @RequestParam(required = false) Long studentId,
            @RequestParam int points,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (studentId != null) {
            SecurityUtils.requireSelf(claims, studentId);
        }
        return Map.of("studentId", claims.userId(), "rewardPoints", rewardService.redeem(claims.userId(), points));
    }
}
