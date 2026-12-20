package com.edumarket.core.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class CompetitorEntryDto {

    private final Long recordId;
    private final String competitorName;
    private final BigDecimal competitorPrice;
    private final String competitionUrl;
    private final BigDecimal differenceFromEduMarket;
    private final BigDecimal percentageDiffVsCompetitor;
    private final LocalDateTime recordedAt;

    public CompetitorEntryDto(Long recordId, String competitorName, BigDecimal competitorPrice,
                              String competitionUrl, BigDecimal differenceFromEduMarket,
                              BigDecimal percentageDiffVsCompetitor, LocalDateTime recordedAt) {
        this.recordId = recordId;
        this.competitorName = competitorName;
        this.competitorPrice = competitorPrice;
        this.competitionUrl = competitionUrl;
        this.differenceFromEduMarket = differenceFromEduMarket;
        this.percentageDiffVsCompetitor = percentageDiffVsCompetitor;
        this.recordedAt = recordedAt;
    }

    public Long getRecordId() { return recordId; }
    public String getCompetitorName() { return competitorName; }
    public BigDecimal getCompetitorPrice() { return competitorPrice; }
    public String getCompetitionUrl() { return competitionUrl; }
    public BigDecimal getDifferenceFromEduMarket() { return differenceFromEduMarket; }
    public BigDecimal getPercentageDiffVsCompetitor() { return percentageDiffVsCompetitor; }
    public LocalDateTime getRecordedAt() { return recordedAt; }
}
