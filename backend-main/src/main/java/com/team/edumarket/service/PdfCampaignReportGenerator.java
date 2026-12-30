package com.team.edumarket.service;

import com.team.edumarket.dto.CampaignAuditLogDto;
import com.team.edumarket.dto.CampaignPerformanceDto;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Generates standards-compliant PDF 1.4 executive campaign audit reports using pure Java
 * so downloadable PDF reports work without external binary or font dependencies.
 */
@Component
public class PdfCampaignReportGenerator {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int MAX_AUDIT_ROWS = 16;

    public byte[] generateCampaignAuditPdf(CampaignPerformanceDto campaign, List<CampaignAuditLogDto> logs) {
        if (campaign == null) {
            throw new IllegalArgumentException("Campaign data is required to generate a PDF report.");
        }
        List<CampaignAuditLogDto> safeLogs = logs == null ? List.of() : logs;
        StringBuilder stream = new StringBuilder();

        // Top Indigo-Slate banner (A4: 595 x 842 pt)
        fillRect(stream, 0, 742, 595, 100, 0.06, 0.09, 0.16);
        // Indigo accent stripe along bottom of banner
        fillRect(stream, 0, 738, 595, 4, 0.31, 0.27, 0.90);

        drawText(stream, "F2", 20, 42, 794, 1.0, 1.0, 1.0, "EduMarket");
        drawText(stream, "F1", 10, 42, 774, 0.78, 0.82, 0.99, "Growth Analytics & Campaign Compliance");
        drawText(stream, "F2", 13, 376, 794, 1.0, 1.0, 1.0, "CAMPAIGN AUDIT REPORT");
        drawText(stream, "F1", 9, 376, 774, 0.78, 0.82, 0.99,
                "Campaign ID: #" + (campaign.getCampaignId() != null ? campaign.getCampaignId() : "-")
                        + "  |  " + LocalDateTime.now().format(TS_FMT));

        // Financial summary strip
        double budget = nonNull(campaign.getBudget());
        double spend = nonNull(campaign.getTotalSpend());
        double revenue = nonNull(campaign.getTotalRevenue());
        double roi = nonNull(campaign.getRoiPercent());

        drawText(stream, "F2", 11, 42, 712, 0.06, 0.09, 0.16,
                "Campaign: " + safe(campaign.getCampaignName(), 58));

        fillRect(stream, 42, 650, 511, 50, 0.97, 0.98, 0.99);
        strokeRect(stream, 42, 650, 511, 50, 0.89, 0.91, 0.94);

        drawSummaryMetric(stream, 56, 682, "BUDGET", money(budget), 0.06, 0.09, 0.16);
        drawSummaryMetric(stream, 184, 682, "TOTAL SPEND", money(spend), 0.71, 0.33, 0.04);
        drawSummaryMetric(stream, 312, 682, "ATTRIBUTED REVENUE", money(revenue), 0.02, 0.59, 0.41);
        drawSummaryMetric(stream, 456, 682, "ROI", String.format(Locale.US, "%.2f%%", roi),
                roi >= 0 ? 0.02 : 0.73, roi >= 0 ? 0.59 : 0.11, roi >= 0 ? 0.41 : 0.11);

        // Performance metrics bar
        long impressions = nonNull(campaign.getImpressions());
        long clicks = nonNull(campaign.getClicks());
        double ctr = nonNull(campaign.getCtrPercent());
        long conversions = nonNull(campaign.getConversions());

        fillRect(stream, 42, 594, 511, 44, 0.93, 0.95, 1.0);
        strokeRect(stream, 42, 594, 511, 44, 0.78, 0.82, 0.99);

        drawSummaryMetric(stream, 56, 622, "IMPRESSIONS", String.format(Locale.US, "%,d", impressions), 0.19, 0.18, 0.51);
        drawSummaryMetric(stream, 184, 622, "CLICKS", String.format(Locale.US, "%,d", clicks), 0.19, 0.18, 0.51);
        drawSummaryMetric(stream, 312, 622, "CTR", String.format(Locale.US, "%.2f%%", ctr), 0.31, 0.27, 0.90);
        drawSummaryMetric(stream, 456, 622, "CONVERSIONS", String.format(Locale.US, "%,d", conversions), 0.19, 0.18, 0.51);

        // Audit Trail section header
        drawText(stream, "F2", 11, 42, 568, 0.06, 0.09, 0.16,
                "CAMPAIGN AUDIT TRAIL (" + safeLogs.size() + " entr" + (safeLogs.size() == 1 ? "y" : "ies") + ")");
        drawLine(stream, 42, 561, 553, 561, 0.89, 0.91, 0.94);

        // Table header
        int tableTop = 550;
        fillRect(stream, 42, tableTop - 22, 511, 22, 0.06, 0.09, 0.16);
        drawText(stream, "F2", 8, 50, tableTop - 15, 1, 1, 1, "AUDIT ID");
        drawText(stream, "F2", 8, 102, tableTop - 15, 1, 1, 1, "ACTION");
        drawText(stream, "F2", 8, 212, tableTop - 15, 1, 1, 1, "DESCRIPTION");
        drawText(stream, "F2", 8, 456, tableTop - 15, 1, 1, 1, "TIMESTAMP");

        int y = tableTop - 38;
        if (safeLogs.isEmpty()) {
            drawText(stream, "F1", 9, 50, y, 0.39, 0.45, 0.55,
                    "No audit log entries recorded for this campaign yet.");
        } else {
            int rowCount = Math.min(safeLogs.size(), MAX_AUDIT_ROWS);
            for (int i = 0; i < rowCount; i++) {
                CampaignAuditLogDto log = safeLogs.get(i);
                if (i % 2 == 1) {
                    fillRect(stream, 42, y - 6, 511, 22, 0.97, 0.98, 0.99);
                }
                String auditId = log.getAuditId() != null ? "#" + log.getAuditId() : "-";
                drawText(stream, "F1", 8, 50, y, 0.20, 0.25, 0.33, safe(auditId, 9));
                drawText(stream, "F2", 8, 102, y, 0.31, 0.27, 0.90, safe(log.getAction(), 20));
                drawText(stream, "F1", 8, 212, y, 0.12, 0.16, 0.24, safe(log.getDescription(), 48));
                drawText(stream, "F1", 8, 456, y, 0.39, 0.45, 0.55, safe(log.getActionDate(), 19));
                drawLine(stream, 42, y - 6, 553, y - 6, 0.91, 0.93, 0.96);
                y -= 24;
            }

            if (safeLogs.size() > MAX_AUDIT_ROWS) {
                int remaining = safeLogs.size() - MAX_AUDIT_ROWS;
                drawText(stream, "F1", 8, 50, y - 4, 0.39, 0.45, 0.55,
                        "... " + remaining + " additional audit log entr" + (remaining == 1 ? "y" : "ies")
                                + " omitted. Download the CSV export for the complete trail.");
            }
        }

        // Footer
        drawLine(stream, 42, 72, 553, 72, 0.86, 0.89, 0.94);
        drawText(stream, "F1", 9, 42, 54, 0.39, 0.45, 0.55,
                "Generated by EduMarket Campaign Analytics & Compliance Reporting Engine.");
        drawText(stream, "F1", 8, 42, 40, 0.52, 0.56, 0.64,
                "This executive report summarizes campaign financial metrics and recorded audit events.");

        return assemblePdfDocument(stream.toString());
    }

    private void drawSummaryMetric(StringBuilder stream, int x, int labelY,
                                   String label, String value, double r, double g, double b) {
        drawText(stream, "F2", 8, x, labelY, 0.39, 0.45, 0.55, label);
        drawText(stream, "F2", 12, x, labelY - 19, r, g, b, value);
    }

    private byte[] assemblePdfDocument(String contentStream) {
        byte[] streamBytes = contentStream.getBytes(StandardCharsets.ISO_8859_1);
        List<String> objects = List.of(
                "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
                "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
                "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                        + "/Resources << /Font << /F1 4 0 R /F2 5 0 R >> >> /Contents 6 0 R >>\nendobj\n",
                "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
                "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>\nendobj\n",
                "6 0 obj\n<< /Length " + streamBytes.length + " >>\nstream\n"
                        + contentStream + "endstream\nendobj\n"
        );

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeAscii(out, "%PDF-1.4\n");

        List<Integer> offsets = new ArrayList<>();
        for (String obj : objects) {
            offsets.add(out.size());
            writeBytes(out, obj.getBytes(StandardCharsets.ISO_8859_1));
        }

        int xrefOffset = out.size();
        writeAscii(out, "xref\n");
        writeAscii(out, "0 " + (objects.size() + 1) + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (int offset : offsets) {
            writeAscii(out, String.format(Locale.US, "%010d 00000 n \n", offset));
        }

        writeAscii(out, "trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\n");
        writeAscii(out, "startxref\n" + xrefOffset + "\n%%EOF\n");
        return out.toByteArray();
    }

    private void fillRect(StringBuilder sb, int x, int y, int w, int h, double r, double g, double b) {
        sb.append(String.format(Locale.US, "%.2f %.2f %.2f rg %d %d %d %d re f\n", r, g, b, x, y, w, h));
    }

    private void strokeRect(StringBuilder sb, int x, int y, int w, int h, double r, double g, double b) {
        sb.append(String.format(Locale.US, "%.2f %.2f %.2f RG 0.8 w %d %d %d %d re S\n", r, g, b, x, y, w, h));
    }

    private void drawLine(StringBuilder sb, int x1, int y1, int x2, int y2, double r, double g, double b) {
        sb.append(String.format(Locale.US, "%.2f %.2f %.2f RG 0.7 w %d %d m %d %d l S\n", r, g, b, x1, y1, x2, y2));
    }

    private void drawText(StringBuilder sb, String font, int size, int x, int y,
                          double r, double g, double b, String text) {
        sb.append(String.format(Locale.US, "BT /%s %d Tf %.2f %.2f %.2f rg %d %d Td (%s) Tj ET\n",
                font, size, r, g, b, x, y, escapePdf(text)));
    }

    private String escapePdf(String text) {
        if (text == null) return "";
        StringBuilder clean = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 32 || c > 126) {
                clean.append(' ');
            } else if (c == '\\' || c == '(' || c == ')') {
                clean.append('\\').append(c);
            } else {
                clean.append(c);
            }
        }
        return clean.toString();
    }

    private String safe(String value, int maxLen) {
        if (value == null || value.isBlank()) return "-";
        String trimmed = value.trim();
        if (trimmed.length() <= maxLen) return trimmed;
        return trimmed.substring(0, Math.max(0, maxLen - 3)) + "...";
    }

    private String money(double value) {
        return String.format(Locale.US, "BDT %,.2f", value);
    }

    private double nonNull(Double value) {
        return value == null ? 0.0 : value;
    }

    private long nonNull(Long value) {
        return value == null ? 0L : value;
    }

    private void writeAscii(ByteArrayOutputStream out, String text) {
        writeBytes(out, text.getBytes(StandardCharsets.US_ASCII));
    }

    private void writeBytes(ByteArrayOutputStream out, byte[] bytes) {
        out.write(bytes, 0, bytes.length);
    }
}
