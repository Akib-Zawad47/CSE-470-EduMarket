package com.team.edumarket.controller;

import com.team.edumarket.dto.AdminActionRequest;
import com.team.edumarket.dto.RefundResponseDto;
import com.team.edumarket.model.Refund;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.AdminRefundService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Admin refund execution endpoints backed by the Phase 4 refunds ledger.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminRefundController {

    private final AdminRefundService adminRefundService;

    public AdminRefundController(AdminRefundService adminRefundService) {
        this.adminRefundService = adminRefundService;
    }

    @GetMapping("/refunds")
    public ResponseEntity<List<Refund>> listRefunds() {
        return ResponseEntity.ok(adminRefundService.listRefunds());
    }

    @PostMapping("/payments/{paymentId}/refund")
    public ResponseEntity<RefundResponseDto> refundPayment(
            @PathVariable Long paymentId,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(adminRefundService.processRefund(paymentId, claims.userId(), reason));
    }
}
