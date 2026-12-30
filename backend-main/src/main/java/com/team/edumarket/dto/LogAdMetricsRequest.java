package com.team.edumarket.dto;

import java.math.BigDecimal;

public record LogAdMetricsRequest(
        Long impressions,
        Long clicks,
        Long conversions,
        BigDecimal adSpend,
        BigDecimal revenue
) {}
