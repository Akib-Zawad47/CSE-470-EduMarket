package com.team.edumarket.controller;

import com.team.edumarket.model.Referral;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.ReferralService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/referrals")
public class ReferralController {

    private final ReferralService referralService;

    public ReferralController(ReferralService referralService) {
        this.referralService = referralService;
    }

    @PostMapping("/generate")
    public Referral generate(@RequestParam(required = false) Long studentId, Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (studentId != null) {
            SecurityUtils.requireSelf(claims, studentId);
        }
        return referralService.generateCode(claims.userId());
    }

    @PostMapping("/apply")
    public Referral apply(
            @RequestParam String code,
            @RequestParam(required = false) Long studentId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (studentId != null) {
            SecurityUtils.requireSelf(claims, studentId);
        }
        return referralService.applyCode(code, claims.userId());
    }

    @PostMapping("/complete")
    public Object complete(@RequestParam(required = false) Long studentId, Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (studentId != null) {
            SecurityUtils.requireSelf(claims, studentId);
        }
        Optional<Referral> done = referralService.completeReferral(claims.userId());
        if (done.isPresent()) {
            return done.get();
        }
        return Map.of("message", "Nothing to complete: no pending referral, or no paid purchase yet");
    }

    @GetMapping("/mine")
    public List<Referral> mine(@RequestParam(required = false) Long studentId, Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (studentId != null) {
            SecurityUtils.requireSelf(claims, studentId);
        }
        return referralService.findMine(claims.userId());
    }
}
