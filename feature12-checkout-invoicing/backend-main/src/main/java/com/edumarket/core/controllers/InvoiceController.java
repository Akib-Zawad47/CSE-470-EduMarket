package com.edumarket.core.controllers;

import com.edumarket.core.dto.InvoiceSummaryDto;
import com.edumarket.core.services.InvoiceService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/v1/invoices")
@CrossOrigin(originPatterns = "*")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping
    public ResponseEntity<List<InvoiceSummaryDto>> listInvoices(
            @RequestParam(required = false) Long studentId
    ) {
        return ResponseEntity.ok(invoiceService.listInvoices(studentId));
    }

    @GetMapping("/{invoiceId}")
    public ResponseEntity<InvoiceSummaryDto> getInvoice(@PathVariable Long invoiceId) {
        return ResponseEntity.ok(invoiceService.getInvoice(invoiceId));
    }

    @GetMapping("/{invoiceId}/pdf")
    public ResponseEntity<byte[]> downloadInvoicePdf(@PathVariable Long invoiceId) {
        InvoiceSummaryDto invoice = invoiceService.getInvoice(invoiceId);
        byte[] pdfBytes = invoiceService.generateSingleInvoicePdf(invoiceId);
        String safeFile = invoice.invoiceNumber().replaceAll("[^A-Za-z0-9._-]", "_");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + safeFile + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    @GetMapping("/batch/pdf")
    public ResponseEntity<byte[]> downloadBatchReceiptPdf(@RequestParam String ids) {
        List<Long> invoiceIds = Arrays.stream(ids.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::valueOf)
                .toList();
        byte[] pdfBytes = invoiceService.generateBatchInvoicePdf(invoiceIds);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"EduMarket_Receipt.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }
}
