package com.team.edumarket.dto;

public interface CampaignAuditLogDto {
    Long getAuditId();
    String getAction();
    String getDescription();
    String getActionDate();
}
