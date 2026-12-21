package com.team.edumarket.dto;

public interface CampaignPerformanceDto {
    Long getCampaignId();
    String getCampaignName();
    Double getBudget();
    Long getImpressions();
    Long getClicks();
    Long getConversions();
    Double getTotalSpend();
    Double getTotalRevenue();
    Double getCtrPercent();
    Double getRoiPercent();
}
