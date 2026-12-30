package com.team.edumarket.controller;

import com.team.edumarket.dto.InvoiceSummaryDto;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.InvoiceService;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping
    public ResponseEntity<List<InvoiceSummaryDto>> listInvoices(
            @RequestParam(required = false) Long studentId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        Long effectiveStudentId;
        if (SecurityUtils.isAdmin(claims)) {
            effectiveStudentId = studentId;
        } else {
            if (studentId != null) {
                SecurityUtils.requireSelf(claims, studentId);
            }
            effectiveStudentId = claims.userId();
        }
        return ResponseEntity.ok(invoiceService.listInvoices(effectiveStudentId));
    }

    @GetMapping("/{invoiceId}")
    public ResponseEntity<InvoiceSummaryDto> getInvoice(
            @PathVariable Long invoiceId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        InvoiceSummaryDto invoice = invoiceService.getInvoice(invoiceId);
        SecurityUtils.requireSelfOrAdmin(claims, invoice.studentId());
        return ResponseEntity.ok(invoice);
    }

    @GetMapping("/{invoiceId}/pdf")
    public ResponseEntity<byte[]> downloadInvoicePdf(
            @PathVariable Long invoiceId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        InvoiceSummaryDto invoice = invoiceService.getInvoice(invoiceId);
        SecurityUtils.requireSelfOrAdmin(claims, invoice.studentId());

        byte[] pdfBytes = invoiceService.generateSingleInvoicePdf(invoiceId);
        String safeFile = invoice.invoiceNumber().replaceAll("[^A-Za-z0-9._-]", "_");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + safeFile + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    @GetMapping("/batch/pdf")
    public ResponseEntity<byte[]> downloadBatchReceiptPdf(
            @RequestParam String ids,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        List<Long> invoiceIds;
        try {
            invoiceIds = Arrays.stream(ids.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(Long::valueOf)
                    .distinct()
                    .toList();
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid invoice ID list.");
        }

        Long requiredOwnerId = SecurityUtils.isAdmin(claims) ? null : claims.userId();
        byte[] pdfBytes = invoiceService.generateBatchInvoicePdf(invoiceIds, requiredOwnerId);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"EduMarket_Receipt.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }
}
