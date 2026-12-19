package com.edumarket.core.dto;

import java.math.BigDecimal;
import java.util.List;

public class CompetitorBenchmarkReport {

    private final Long courseId;
    private final String courseTitle;
    private final BigDecimal eduMarketPrice;
    private final int competitorCount;
    private final BigDecimal averageCompetitorPrice;
    private final BigDecimal lowestCompetitorPrice;
    private final BigDecimal highestCompetitorPrice;
    private final BigDecimal priceDifferenceFromAverage;
    private final BigDecimal percentageDifferenceFromAverage;
    private final String marketPosition;
    private final String recommendation;
    private final List<CompetitorEntryDto> entries;

    public CompetitorBenchmarkReport(Long courseId, String courseTitle, BigDecimal eduMarketPrice,
                                     int competitorCount, BigDecimal averageCompetitorPrice,
                                     BigDecimal lowestCompetitorPrice, BigDecimal highestCompetitorPrice,
                                     BigDecimal priceDifferenceFromAverage, BigDecimal percentageDifferenceFromAverage,
                                     String marketPosition, String recommendation,
                                     List<CompetitorEntryDto> entries) {
        this.courseId = courseId;
        this.courseTitle = courseTitle;
        this.eduMarketPrice = eduMarketPrice;
        this.competitorCount = competitorCount;
        this.averageCompetitorPrice = averageCompetitorPrice;
        this.lowestCompetitorPrice = lowestCompetitorPrice;
        this.highestCompetitorPrice = highestCompetitorPrice;
        this.priceDifferenceFromAverage = priceDifferenceFromAverage;
        this.percentageDifferenceFromAverage = percentageDifferenceFromAverage;
        this.marketPosition = marketPosition;
        this.recommendation = recommendation;
        this.entries = entries;
    }

    public Long getCourseId() { return courseId; }
    public String getCourseTitle() { return courseTitle; }
    public BigDecimal getEduMarketPrice() { return eduMarketPrice; }
    public int getCompetitorCount() { return competitorCount; }
    public BigDecimal getAverageCompetitorPrice() { return averageCompetitorPrice; }
    public BigDecimal getLowestCompetitorPrice() { return lowestCompetitorPrice; }
    public BigDecimal getHighestCompetitorPrice() { return highestCompetitorPrice; }
    public BigDecimal getPriceDifferenceFromAverage() { return priceDifferenceFromAverage; }
    public BigDecimal getPercentageDifferenceFromAverage() { return percentageDifferenceFromAverage; }
    public String getMarketPosition() { return marketPosition; }
    public String getRecommendation() { return recommendation; }
    public List<CompetitorEntryDto> getEntries() { return entries; }
}
