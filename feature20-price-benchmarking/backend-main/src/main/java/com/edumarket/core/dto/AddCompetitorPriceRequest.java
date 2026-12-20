package com.edumarket.core.dto;

import java.math.BigDecimal;

public class AddCompetitorPriceRequest {

    private Long courseId;
    private String competitorName;
    private BigDecimal competitorPrice;
    private String competitionUrl;

    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }
    public String getCompetitorName() { return competitorName; }
    public void setCompetitorName(String competitorName) { this.competitorName = competitorName; }
    public BigDecimal getCompetitorPrice() { return competitorPrice; }
    public void setCompetitorPrice(BigDecimal competitorPrice) { this.competitorPrice = competitorPrice; }
    public String getCompetitionUrl() { return competitionUrl; }
    public void setCompetitionUrl(String competitionUrl) { this.competitionUrl = competitionUrl; }
}
