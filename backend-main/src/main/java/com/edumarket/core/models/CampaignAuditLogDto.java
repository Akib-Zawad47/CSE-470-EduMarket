package com.edumarket.core.models;

public interface CampaignAuditLogDto {
    Long getAuditId();
    String getAction();
    String getDescription();
    String getActionDate();
}