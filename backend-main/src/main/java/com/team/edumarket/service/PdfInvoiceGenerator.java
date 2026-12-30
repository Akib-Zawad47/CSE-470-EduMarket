package com.team.edumarket.service;

import com.team.edumarket.dto.InvoiceSummaryDto;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Generates standards-compliant PDF 1.4 invoice and receipt documents using pure Java
 * so downloadable PDF invoices work without external binary or font dependencies.
 */
@Component
public class PdfInvoiceGenerator {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public byte[] generateSingleInvoice(InvoiceSummaryDto invoice) {
        return generateReceiptPdf(List.of(invoice), invoice.invoiceNumber());
    }

    public byte[] generateBatchReceipt(List<InvoiceSummaryDto> invoices) {
        if (invoices == null || invoices.isEmpty()) {
            throw new IllegalArgumentException("At least one invoice is required to generate a PDF.");
        }
        String titleNumber = invoices.size() == 1
                ? invoices.get(0).invoiceNumber()
                : invoices.get(0).invoiceNumber() + " (+" + (invoices.size() - 1) + ")";
        return generateReceiptPdf(invoices, titleNumber);
    }

    private byte[] generateReceiptPdf(List<InvoiceSummaryDto> invoices, String headerInvoiceRef) {
        InvoiceSummaryDto primary = invoices.get(0);
        StringBuilder stream = new StringBuilder();

        // Top navy banner (A4: 595 x 842 pt)
        fillRect(stream, 0, 742, 595, 100, 0.09, 0.21, 0.42);
        drawText(stream, "F2", 20, 42, 792, 1, 1, 1, "EduMarket");
        drawText(stream, "F1", 10, 42, 772, 0.82, 0.89, 0.98, "EdTech Course Marketing & Student Acquisition Platform");
        drawText(stream, "F2", 14, 415, 792, 1, 1, 1, "OFFICIAL INVOICE");
        drawText(stream, "F1", 10, 415, 772, 0.82, 0.89, 0.98, safe(headerInvoiceRef, 28));

        // Status pill background
        fillRect(stream, 42, 686, 511, 38, 0.95, 0.97, 1.0);
        strokeRect(stream, 42, 686, 511, 38, 0.84, 0.89, 0.95);
        drawText(stream, "F2", 9, 54, 709, 0.35, 0.41, 0.51, "ISSUE DATE");
        drawText(stream, "F1", 10, 54, 694, 0.08, 0.12, 0.20,
                primary.issueDate() != null ? primary.issueDate().format(DATE_FMT) : "-");

        drawText(stream, "F2", 9, 170, 709, 0.35, 0.41, 0.51, "PAYMENT METHOD");
        drawText(stream, "F1", 10, 170, 694, 0.08, 0.12, 0.20, safe(primary.paymentMethod(), 18));

        drawText(stream, "F2", 9, 310, 709, 0.35, 0.41, 0.51, "TRANSACTION TIME");
        drawText(stream, "F1", 10, 310, 694, 0.08, 0.12, 0.20,
                primary.transactionDate() != null ? primary.transactionDate().format(TS_FMT) : "-");

        drawText(stream, "F2", 9, 465, 709, 0.35, 0.41, 0.51, "STATUS");
        drawText(stream, "F2", 10, 465, 694, 0.04, 0.55, 0.34, safe(primary.paymentStatus(), 12));

        // Billed To section
        drawText(stream, "F2", 11, 42, 658, 0.09, 0.21, 0.42, "BILLED TO");
        drawLine(stream, 42, 651, 553, 651, 0.85, 0.88, 0.93);
        drawText(stream, "F2", 11, 42, 634, 0.08, 0.12, 0.20, safe(primary.studentName(), 48));
        drawText(stream, "F1", 10, 42, 619, 0.30, 0.35, 0.44,
                "Email: " + safe(primary.studentEmail(), 48) + "   |   Student ID: #" + primary.studentId());
        String academic = buildAcademicLine(primary);
        if (!academic.isEmpty()) {
            drawText(stream, "F1", 10, 42, 604, 0.30, 0.35, 0.44, academic);
        }

        // Itemized table header
        int tableTop = 576;
        fillRect(stream, 42, tableTop - 22, 511, 22, 0.14, 0.27, 0.50);
        drawText(stream, "F2", 9, 50, tableTop - 15, 1, 1, 1, "INVOICE #");
        drawText(stream, "F2", 9, 130, tableTop - 15, 1, 1, 1, "COURSE");
        drawText(stream, "F2", 9, 296, tableTop - 15, 1, 1, 1, "PROMO / COUPON");
        drawText(stream, "F2", 9, 412, tableTop - 15, 1, 1, 1, "PRICE");
        drawText(stream, "F2", 9, 462, tableTop - 15, 1, 1, 1, "SAVINGS");
        drawText(stream, "F2", 9, 510, tableTop - 15, 1, 1, 1, "NET");

        int y = tableTop - 40;
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalSavings = BigDecimal.ZERO;
        BigDecimal grandTotal = BigDecimal.ZERO;

        int maxRows = Math.min(invoices.size(), 14);
        for (int i = 0; i < maxRows; i++) {
            InvoiceSummaryDto row = invoices.get(i);
            if (i % 2 == 1) {
                fillRect(stream, 42, y - 6, 511, 22, 0.97, 0.98, 0.99);
            }
            BigDecimal orig = nonNull(row.originalPrice());
            BigDecimal disc = nonNull(row.discountAmount());
            BigDecimal net = nonNull(row.totalAmount());
            subtotal = subtotal.add(orig);
            totalSavings = totalSavings.add(disc);
            grandTotal = grandTotal.add(net);

            String promoLabel = row.couponCode() != null && !row.couponCode().isBlank()
                    ? row.couponCode() + (row.promotionType() != null ? " (" + row.promotionType() + ")" : "")
                    : "-";

            drawText(stream, "F1", 9, 50, y, 0.12, 0.16, 0.24, safe(row.invoiceNumber(), 14));
            drawText(stream, "F1", 9, 130, y, 0.12, 0.16, 0.24, safe(row.courseTitle(), 29));
            drawText(stream, "F1", 8, 296, y, 0.30, 0.35, 0.44, safe(promoLabel, 22));
            drawText(stream, "F1", 9, 412, y, 0.12, 0.16, 0.24, money(orig));
            drawText(stream, "F1", 9, 462, y, 0.04, 0.55, 0.34, "-" + money(disc));
            drawText(stream, "F2", 9, 510, y, 0.08, 0.12, 0.20, money(net));

            drawLine(stream, 42, y - 6, 553, y - 6, 0.90, 0.92, 0.95);
            y -= 24;
        }

        // Totals summary box
        int summaryTop = Math.max(y - 16, 150);
        fillRect(stream, 330, summaryTop - 82, 223, 82, 0.96, 0.98, 1.0);
        strokeRect(stream, 330, summaryTop - 82, 223, 82, 0.82, 0.87, 0.94);

        drawText(stream, "F1", 10, 344, summaryTop - 20, 0.30, 0.35, 0.44, "Subtotal:");
        drawText(stream, "F1", 10, 478, summaryTop - 20, 0.12, 0.16, 0.24, money(subtotal));

        drawText(stream, "F1", 10, 344, summaryTop - 38, 0.30, 0.35, 0.44, "Discounts & Points:");
        drawText(stream, "F1", 10, 478, summaryTop - 38, 0.04, 0.55, 0.34, "-" + money(totalSavings));

        drawLine(stream, 342, summaryTop - 48, 541, summaryTop - 48, 0.82, 0.87, 0.94);
        drawText(stream, "F2", 12, 344, summaryTop - 68, 0.09, 0.21, 0.42, "TOTAL PAID:");
        drawText(stream, "F2", 12, 478, summaryTop - 68, 0.09, 0.21, 0.42, money(grandTotal));

        // Footer
        drawLine(stream, 42, 72, 553, 72, 0.86, 0.89, 0.94);
        drawText(stream, "F1", 9, 42, 54, 0.42, 0.47, 0.56,
                "Generated by EduMarket Integrated Checkout & Invoicing System. Thank you for learning with us.");
        drawText(stream, "F1", 8, 42, 40, 0.52, 0.56, 0.64,
                "This electronic invoice serves as official proof of enrollment and payment.");

        return assemblePdfDocument(stream.toString());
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
            writeAscii(out, String.format("%010d 00000 n \n", offset));
        }

        writeAscii(out, "trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\n");
        writeAscii(out, "startxref\n" + xrefOffset + "\n%%EOF\n");
        return out.toByteArray();
    }

    private String buildAcademicLine(InvoiceSummaryDto row) {
        List<String> parts = new ArrayList<>();
        if (row.studentMajor() != null && !row.studentMajor().isBlank()) {
            parts.add("Major: " + row.studentMajor());
        }
        if (row.studentLevel() != null && !row.studentLevel().isBlank()) {
            parts.add("Level: " + row.studentLevel());
        }
        return String.join("   |   ", parts);
    }

    private void fillRect(StringBuilder sb, int x, int y, int w, int h, double r, double g, double b) {
        sb.append(String.format("%.2f %.2f %.2f rg %d %d %d %d re f\n", r, g, b, x, y, w, h));
    }

    private void strokeRect(StringBuilder sb, int x, int y, int w, int h, double r, double g, double b) {
        sb.append(String.format("%.2f %.2f %.2f RG 0.8 w %d %d %d %d re S\n", r, g, b, x, y, w, h));
    }

    private void drawLine(StringBuilder sb, int x1, int y1, int x2, int y2, double r, double g, double b) {
        sb.append(String.format("%.2f %.2f %.2f RG 0.7 w %d %d m %d %d l S\n", r, g, b, x1, y1, x2, y2));
    }

    private void drawText(StringBuilder sb, String font, int size, int x, int y,
                          double r, double g, double b, String text) {
        sb.append(String.format("BT /%s %d Tf %.2f %.2f %.2f rg %d %d Td (%s) Tj ET\n",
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

    private String money(BigDecimal value) {
        return String.format(Locale.US, "BDT %,.2f", nonNull(value).setScale(2, RoundingMode.HALF_UP).doubleValue());
    }

    private BigDecimal nonNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private void writeAscii(ByteArrayOutputStream out, String text) {
        writeBytes(out, text.getBytes(StandardCharsets.US_ASCII));
    }

    private void writeBytes(ByteArrayOutputStream out, byte[] bytes) {
        out.write(bytes, 0, bytes.length);
    }
}
