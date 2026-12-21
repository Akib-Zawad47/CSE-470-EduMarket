package com.team.edumarket.service;

import com.team.edumarket.dto.CampaignAuditLogDto;
import com.team.edumarket.dto.CampaignPerformanceDto;
import com.team.edumarket.repository.AnalyticsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private AnalyticsRepository analyticsRepository;

    private ReportService reportService;

    @BeforeEach
    void setUp() {
        reportService = new ReportService(analyticsRepository, new PdfCampaignReportGenerator());
    }

    @Test
    void generateCampaignAuditCsvIncludesSummaryAndAuditTrail() {
        CampaignPerformanceDto campaign = stubCampaign(1L, "Spring Promo", 1000.0, 5000L, 250L, 5.0, 20L, 400.0, 1200.0, 200.0);
        CampaignAuditLogDto log = stubLog(10L, "CAMPAIGN_CREATED", "Created campaign 'Spring Promo'", "2026-12-20 10:15");

        when(analyticsRepository.findCampaignPerformanceById(1L)).thenReturn(Optional.of(campaign));
        when(analyticsRepository.findAuditLogsByCampaignId(1L)).thenReturn(List.of(log));

        String csv = reportService.generateCampaignAuditCsv(1L);

        assertTrue(csv.contains("CAMPAIGN PERFORMANCE SUMMARY"));
        assertTrue(csv.contains("Spring Promo"));
        assertTrue(csv.contains("CAMPAIGN AUDIT TRAIL"));
        assertTrue(csv.contains("CAMPAIGN_CREATED"));
    }

    @Test
    void generateCampaignAuditPdfReturnsValidPdfDocument() {
        CampaignPerformanceDto campaign = stubCampaign(2L, "Winter Flash Sale", 800.0, 4200L, 310L, 7.38, 18L, 250.0, 950.0, 280.0);
        CampaignAuditLogDto log = stubLog(21L, "METRICS_RECORDED", "Logged 4200 impressions, 310 clicks", "2026-12-21 09:00");

        when(analyticsRepository.findCampaignPerformanceById(2L)).thenReturn(Optional.of(campaign));
        when(analyticsRepository.findAuditLogsByCampaignId(2L)).thenReturn(List.of(log));

        byte[] pdfBytes = reportService.generateCampaignAuditPdf(2L);
        String pdfText = new String(pdfBytes, StandardCharsets.ISO_8859_1);

        assertTrue(pdfBytes.length > 0);
        assertTrue(pdfText.startsWith("%PDF-1.4\n"));
        assertTrue(pdfText.contains("Winter Flash Sale"));
        assertTrue(pdfText.contains("METRICS_RECORDED"));
        assertTrue(pdfText.trim().endsWith("%%EOF"));
    }

    @Test
    void missingCampaignThrowsIllegalArgumentExceptionForCsvAndPdf() {
        when(analyticsRepository.findCampaignPerformanceById(99L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> reportService.generateCampaignAuditCsv(99L));
        assertThrows(IllegalArgumentException.class, () -> reportService.generateCampaignAuditPdf(99L));
    }

    private CampaignPerformanceDto stubCampaign(Long id, String name, Double budget, Long impressions, Long clicks,
                                                Double ctr, Long conversions, Double spend, Double revenue, Double roi) {
        return new CampaignPerformanceDto() {
            @Override public Long getCampaignId() { return id; }
            @Override public String getCampaignName() { return name; }
            @Override public Double getBudget() { return budget; }
            @Override public Long getImpressions() { return impressions; }
            @Override public Long getClicks() { return clicks; }
            @Override public Long getConversions() { return conversions; }
            @Override public Double getTotalSpend() { return spend; }
            @Override public Double getTotalRevenue() { return revenue; }
            @Override public Double getCtrPercent() { return ctr; }
            @Override public Double getRoiPercent() { return roi; }
        };
    }

    private CampaignAuditLogDto stubLog(Long id, String action, String description, String date) {
        return new CampaignAuditLogDto() {
            @Override public Long getAuditId() { return id; }
            @Override public String getAction() { return action; }
            @Override public String getDescription() { return description; }
            @Override public String getActionDate() { return date; }
        };
    }
}
