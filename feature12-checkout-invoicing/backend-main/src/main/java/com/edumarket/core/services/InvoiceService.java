package com.edumarket.core.services;

import com.edumarket.core.dto.InvoiceSummaryDto;
import com.edumarket.core.repositories.InvoiceRepository;
import com.edumarket.core.repositories.InvoiceRepository.InvoiceDetailProjection;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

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
        if (invoiceIds == null || invoiceIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide at least one invoice ID.");
        }
        List<InvoiceSummaryDto> invoices = invoiceRepository.findInvoiceDetailsByIds(invoiceIds).stream()
                .map(this::toDto)
                .toList();
        if (invoices.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No matching invoices found.");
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
                row.getIssueDate() != null ? row.getIssueDate().toLocalDate() : null,
                row.getTransactionDate() != null ? row.getTransactionDate().toLocalDateTime() : null
        );
    }
}
