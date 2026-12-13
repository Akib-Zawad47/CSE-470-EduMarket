package com.edumarket.core.models;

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