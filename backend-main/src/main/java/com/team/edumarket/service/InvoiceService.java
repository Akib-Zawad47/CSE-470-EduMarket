package com.team.edumarket.service;

import com.team.edumarket.dto.InvoiceSummaryDto;
import com.team.edumarket.repository.InvoiceRepository;
import com.team.edumarket.repository.InvoiceRepository.InvoiceDetailProjection;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final PdfInvoiceGenerator pdfInvoiceGenerator;

    public InvoiceService(InvoiceRepository invoiceRepository, PdfInvoiceGenerator pdfInvoiceGenerator) {
        this.invoiceRepository = invoiceRepository;
        this.pdfInvoiceGenerator = pdfInvoiceGenerator;
    }

    public List<InvoiceSummaryDto> listInvoices(Long studentId) {
        return invoiceRepository.findInvoiceDetails(studentId).stream()
                .map(this::toDto)
                .toList();
    }

    public InvoiceSummaryDto getInvoice(Long invoiceId) {
        InvoiceDetailProjection row = invoiceRepository.findInvoiceDetailById(invoiceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invoice not found: " + invoiceId));
        return toDto(row);
    }

    public byte[] generateSingleInvoicePdf(Long invoiceId) {
        InvoiceSummaryDto invoice = getInvoice(invoiceId);
        return pdfInvoiceGenerator.generateSingleInvoice(invoice);
    }

    public byte[] generateBatchInvoicePdf(List<Long> invoiceIds) {
        return generateBatchInvoicePdf(invoiceIds, null);
    }

    public byte[] generateBatchInvoicePdf(List<Long> invoiceIds, Long requiredStudentId) {
        if (invoiceIds == null || invoiceIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide at least one invoice ID.");
        }
        List<InvoiceSummaryDto> invoices = invoiceRepository.findInvoiceDetailsByIds(invoiceIds).stream()
                .map(this::toDto)
                .toList();
        if (invoices.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No matching invoices found.");
        }
        if (requiredStudentId != null) {
            boolean containsForeignInvoice = invoices.stream()
                    .anyMatch(inv -> !requiredStudentId.equals(inv.studentId()));
            if (containsForeignInvoice) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "One or more requested invoices do not belong to your account."
                );
            }
        }
        return pdfInvoiceGenerator.generateBatchReceipt(invoices);
    }

    private InvoiceSummaryDto toDto(InvoiceDetailProjection row) {
        return new InvoiceSummaryDto(
                row.getInvoiceId(),
                row.getInvoiceNumber(),
                row.getPaymentId(),
                row.getEnrollmentId(),
                row.getStudentId(),
                row.getStudentName(),
                row.getStudentEmail(),
                row.getStudentMajor(),
                row.getStudentLevel(),
                row.getCourseId(),
                row.getCourseTitle(),
                row.getOriginalPrice(),
                row.getPromoDiscount(),
                row.getCouponCode(),
                row.getPromotionType(),
                row.getPaymentMethod(),
                row.getPaymentStatus(),
                row.getTotalAmount(),
                toLocalDate(row.getIssueDate()),
                toLocalDateTime(row.getTransactionDate())
        );
    }

    private LocalDate toLocalDate(Object value) {
        if (value == null) return null;
        if (value instanceof LocalDate ld) return ld;
        if (value instanceof Date sqlDate) return sqlDate.toLocalDate();
        if (value instanceof Timestamp ts) return ts.toLocalDateTime().toLocalDate();
        if (value instanceof LocalDateTime ldt) return ldt.toLocalDate();
        if (value instanceof Instant inst) return inst.atZone(ZoneId.systemDefault()).toLocalDate();
        if (value instanceof OffsetDateTime odt) return odt.toLocalDate();
        if (value instanceof java.util.Date utilDate) {
            return utilDate.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        }
        String text = value.toString().trim();
        return text.length() >= 10 ? LocalDate.parse(text.substring(0, 10)) : null;
    }

    private LocalDateTime toLocalDateTime(Object value) {
        if (value == null) return null;
        if (value instanceof LocalDateTime ldt) return ldt;
        if (value instanceof Timestamp ts) return ts.toLocalDateTime();
        if (value instanceof Instant inst) return LocalDateTime.ofInstant(inst, ZoneId.systemDefault());
        if (value instanceof OffsetDateTime odt) return odt.toLocalDateTime();
        if (value instanceof Date sqlDate) return sqlDate.toLocalDate().atStartOfDay();
        if (value instanceof java.util.Date utilDate) {
            return LocalDateTime.ofInstant(utilDate.toInstant(), ZoneId.systemDefault());
        }
        String text = value.toString().trim().replace(' ', 'T');
        return LocalDateTime.parse(text);
    }
}
