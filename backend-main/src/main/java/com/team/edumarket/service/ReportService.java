package com.team.edumarket.service;

import com.team.edumarket.dto.CampaignAuditLogDto;
import com.team.edumarket.dto.CampaignPerformanceDto;
import com.team.edumarket.repository.AnalyticsRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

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
        csv.append("Campaign ID,Campaign Name,Budget (BDT),Impressions,Clicks,CTR (%),Conversions,Total Spend (BDT),Total Revenue (BDT),ROI (%)\n");
        csv.append(String.format(Locale.US, "%d,\"%s\",%.2f,%d,%d,%.2f,%d,%.2f,%.2f,%.2f\n\n",
                campaign.getCampaignId(),
                escapeCsv(campaign.getCampaignName()),
                nonNull(campaign.getBudget()),
                nonNull(campaign.getImpressions()),
                nonNull(campaign.getClicks()),
                nonNull(campaign.getCtrPercent()),
                nonNull(campaign.getConversions()),
                nonNull(campaign.getTotalSpend()),
                nonNull(campaign.getTotalRevenue()),
                nonNull(campaign.getRoiPercent())
        ));

        // Section 2: Campaign Audit Trail
        csv.append("CAMPAIGN AUDIT TRAIL\n");
        csv.append("Audit ID,Action,Description,Timestamp\n");
        for (CampaignAuditLogDto log : logs) {
            csv.append(String.format(Locale.US, "%d,\"%s\",\"%s\",\"%s\"\n",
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

    /**
     * Escapes quotes, collapses raw line breaks, and neutralizes spreadsheet formula injection
     * (OWASP CSV Injection: cells starting with =, +, -, @, tab, or carriage return are prefixed with ').
     */
    String escapeCsv(String value) {
        if (value == null) return "";
        String cleaned = value.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ');
        String trimmedStart = cleaned.stripLeading();
        if (!trimmedStart.isEmpty()) {
            char first = trimmedStart.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@'
                    || cleaned.charAt(0) == '\t' || cleaned.charAt(0) == '\r') {
                cleaned = "'" + cleaned;
            }
        }
        return cleaned.replace("\"", "\"\"");
    }

    private double nonNull(Double value) {
        return value != null ? value : 0.0;
    }

    private long nonNull(Long value) {
        return value != null ? value : 0L;
    }
}
