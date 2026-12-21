package com.team.edumarket.service;

import com.team.edumarket.dto.CampaignAuditLogDto;
import com.team.edumarket.dto.CampaignPerformanceDto;
import com.team.edumarket.repository.AnalyticsRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ReportService {

    private final AnalyticsRepository analyticsRepository;
    private final PdfCampaignReportGenerator pdfCampaignReportGenerator;

    public ReportService(AnalyticsRepository analyticsRepository,
                         PdfCampaignReportGenerator pdfCampaignReportGenerator) {
        this.analyticsRepository = analyticsRepository;
        this.pdfCampaignReportGenerator = pdfCampaignReportGenerator;
    }

    public String generateCampaignAuditCsv(Long campaignId) {
        CampaignPerformanceDto campaign = analyticsRepository.findCampaignPerformanceById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found: " + campaignId));

        List<CampaignAuditLogDto> logs = analyticsRepository.findAuditLogsByCampaignId(campaignId);

        StringBuilder csv = new StringBuilder();
        // Section 1: Campaign Performance Summary
        csv.append("CAMPAIGN PERFORMANCE SUMMARY\n");
        csv.append("Campaign ID,Campaign Name,Budget ($),Impressions,Clicks,CTR (%),Conversions,Total Spend ($),Total Revenue ($),ROI (%)\n");
        csv.append(String.format("%d,\"%s\",%.2f,%d,%d,%.2f,%d,%.2f,%.2f,%.2f\n\n",
                campaign.getCampaignId(),
                escapeCsv(campaign.getCampaignName()),
                campaign.getBudget(),
                campaign.getImpressions(),
                campaign.getClicks(),
                campaign.getCtrPercent(),
                campaign.getConversions(),
                campaign.getTotalSpend(),
                campaign.getTotalRevenue(),
                campaign.getRoiPercent()
        ));

        // Section 2: Campaign Audit Trail
        csv.append("CAMPAIGN AUDIT TRAIL\n");
        csv.append("Audit ID,Action,Description,Timestamp\n");
        for (CampaignAuditLogDto log : logs) {
            csv.append(String.format("%d,\"%s\",\"%s\",\"%s\"\n",
                    log.getAuditId(),
                    escapeCsv(log.getAction()),
                    escapeCsv(log.getDescription()),
                    escapeCsv(log.getActionDate())
            ));
        }

        return csv.toString();
    }

    public byte[] generateCampaignAuditPdf(Long campaignId) {
        CampaignPerformanceDto campaign = analyticsRepository.findCampaignPerformanceById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found: " + campaignId));

        List<CampaignAuditLogDto> logs = analyticsRepository.findAuditLogsByCampaignId(campaignId);
        return pdfCampaignReportGenerator.generateCampaignAuditPdf(campaign, logs);
    }

    private String escapeCsv(String value) {
        if (value == null) return "";
        return value.replace("\"", "\"\"");
    }
}
