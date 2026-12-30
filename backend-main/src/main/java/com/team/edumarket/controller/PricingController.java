package com.team.edumarket.controller;

import com.team.edumarket.dto.PriceBreakdown;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.DiscountCalculationService;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
public class PricingController {

    private final DiscountCalculationService discountService;

    public PricingController(DiscountCalculationService discountService) {
        this.discountService = discountService;
    }

    @GetMapping("/price-preview")
    public PriceBreakdown preview(@RequestParam(required = false) Long studentId,
                                  @RequestParam List<Long> courseIds,
                                  @RequestParam(required = false) String couponCode,
                                  Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (studentId != null) {
            SecurityUtils.requireSelf(claims, studentId);
        }
        return discountService.calculate(claims.userId(), courseIds, couponCode);
    }
}
