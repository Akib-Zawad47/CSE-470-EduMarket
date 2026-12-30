package com.team.edumarket.dto;

import java.math.BigDecimal;

public record CreateCampaignRequest(
        String campaignName,
        String objective,
        BigDecimal budget,
        Long adminId
) {}
