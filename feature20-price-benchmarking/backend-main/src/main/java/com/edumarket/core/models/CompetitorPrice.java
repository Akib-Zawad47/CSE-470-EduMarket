package com.edumarket.core.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "competitor_prices")
public class CompetitorPrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "record_id")
    private Long recordId;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Column(name = "competitor_name", nullable = false, length = 120)
    private String competitorName;

    @Column(name = "competitor_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal competitorPrice;

    @Column(name = "competition_url", length = 500)
    private String competitionUrl;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    @PrePersist
    void onCreate() {
        if (recordedAt == null) {
            recordedAt = LocalDateTime.now();
        }
    }

    public Long getRecordId() { return recordId; }
    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }
    public String getCompetitorName() { return competitorName; }
    public void setCompetitorName(String competitorName) { this.competitorName = competitorName; }
    public BigDecimal getCompetitorPrice() { return competitorPrice; }
    public void setCompetitorPrice(BigDecimal competitorPrice) { this.competitorPrice = competitorPrice; }
    public String getCompetitionUrl() { return competitionUrl; }
    public void setCompetitionUrl(String competitionUrl) { this.competitionUrl = competitionUrl; }
    public LocalDateTime getRecordedAt() { return recordedAt; }
    public void setRecordedAt(LocalDateTime recordedAt) { this.recordedAt = recordedAt; }
}
