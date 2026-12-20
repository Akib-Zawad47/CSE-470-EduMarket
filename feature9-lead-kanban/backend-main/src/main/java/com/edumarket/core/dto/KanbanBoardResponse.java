package com.edumarket.core.dto;

import com.edumarket.core.models.Lead;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public class KanbanBoardResponse {

    private final long totalLeads;
    private final Map<String, Long> stageCounts;
    private final BigDecimal conversionRatePercent;
    private final BigDecimal averageScore;
    private final Map<String, List<Lead>> columns;

    public KanbanBoardResponse(long totalLeads,
                               Map<String, Long> stageCounts,
                               BigDecimal conversionRatePercent,
                               BigDecimal averageScore,
                               Map<String, List<Lead>> columns) {
        this.totalLeads = totalLeads;
        this.stageCounts = stageCounts;
        this.conversionRatePercent = conversionRatePercent;
        this.averageScore = averageScore;
        this.columns = columns;
    }

    public long getTotalLeads() { return totalLeads; }
    public Map<String, Long> getStageCounts() { return stageCounts; }
    public BigDecimal getConversionRatePercent() { return conversionRatePercent; }
    public BigDecimal getAverageScore() { return averageScore; }
    public Map<String, List<Lead>> getColumns() { return columns; }
}
