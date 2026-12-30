package com.team.edumarket.controller;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.FunnelEvent;
import com.team.edumarket.model.Promotion;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.CheckoutService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/checkout")
public class CheckoutController {

    private final CheckoutService checkoutService;

    public CheckoutController(CheckoutService checkoutService) {
        this.checkoutService = checkoutService;
    }

    @GetMapping("/catalog")
    public ResponseEntity<List<CourseCatalogDto>> getCatalog() {
        return ResponseEntity.ok(checkoutService.getCatalog());
    }

    @GetMapping("/promotions")
    public ResponseEntity<List<Promotion>> getActivePromotions() {
        return ResponseEntity.ok(checkoutService.getActivePromotions());
    }

    @GetMapping("/me")
    public ResponseEntity<StudentSummaryDto> getMyStudentProfile(Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        return ResponseEntity.ok(checkoutService.getStudentSummary(claims.userId()));
    }

    @GetMapping("/students")
    public ResponseEntity<List<StudentSummaryDto>> getStudents(Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (!SecurityUtils.isAdmin(claims)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only administrators may list all students.");
        }
        return ResponseEntity.ok(checkoutService.getStudents());
    }

    @PostMapping("/preview")
    public ResponseEntity<CartPreviewResponse> previewCart(
            @RequestBody CartPreviewRequest request,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cart preview request is required.");
        }
        if (request.getStudentId() != null) {
            SecurityUtils.requireSelf(claims, request.getStudentId());
        }
        request.setStudentId(claims.userId());
        return ResponseEntity.ok(checkoutService.previewCart(request));
    }

    @GetMapping("/gateway/status")
    public ResponseEntity<GatewayStatusDto> getGatewayStatus(
            @RequestParam(required = false) String provider
    ) {
        return ResponseEntity.ok(checkoutService.checkGatewayStatus(provider));
    }

    @PostMapping("/gateway/intent")
    public ResponseEntity<PaymentIntentResponse> createPaymentIntent(
            @RequestBody PaymentIntentRequest request,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment intent request is required.");
        }
        if (request.getStudentId() != null) {
            SecurityUtils.requireSelf(claims, request.getStudentId());
        }
        request.setStudentId(claims.userId());
        return ResponseEntity.ok(checkoutService.createPaymentIntent(request));
    }

    @PostMapping("/process")
    public ResponseEntity<CheckoutResponse> processCheckout(
            @RequestBody CheckoutRequest request,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Checkout request is required.");
        }
        if (request.getStudentId() != null) {
            SecurityUtils.requireSelf(claims, request.getStudentId());
        }
        request.setStudentId(claims.userId());
        return ResponseEntity.ok(checkoutService.processCheckout(request));
    }

    /**
     * SSLCommerz server-to-server IPN webhook (standard application/x-www-form-urlencoded callback).
     * Publicly reachable for gateway callbacks, but strictly verifies val_id, tran_id, currency,
     * and exact amount against the SSLCommerz Order Validation API before activating enrollments.
     */
    @PostMapping(value = "/sslcommerz/ipn", consumes = {MediaType.APPLICATION_FORM_URLENCODED_VALUE, MediaType.ALL_VALUE})
    public ResponseEntity<CheckoutResponse> handleSslCommerzIpnForm(
            @RequestParam(name = "tran_id", required = false) String tranId,
            @RequestParam(name = "val_id", required = false) String valId,
            @RequestParam(name = "status", required = false) String status
    ) {
        return ResponseEntity.ok(checkoutService.handleSslCommerzIpn(tranId, valId, status));
    }

    /**
     * SSLCommerz IPN webhook overload for JSON webhook test harnesses.
     */
    @PostMapping(value = "/sslcommerz/ipn", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CheckoutResponse> handleSslCommerzIpnJson(
            @RequestBody(required = false) Map<String, String> body
    ) {
        String tranId = body != null ? body.get("tran_id") : null;
        String valId = body != null ? body.get("val_id") : null;
        String status = body != null ? body.get("status") : null;
        return ResponseEntity.ok(checkoutService.handleSslCommerzIpn(tranId, valId, status));
    }

    /**
     * Authenticated student return-URL verification endpoint for SSLCommerz.
     */
    @PostMapping("/sslcommerz/verify")
    public ResponseEntity<CheckoutResponse> verifySslCommerzPayment(
            @RequestBody Map<String, String> payload,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (payload == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Verification payload is required.");
        }
        String tranId = payload.getOrDefault("tranId", payload.get("tran_id"));
        String valId = payload.getOrDefault("valId", payload.get("val_id"));
        return ResponseEntity.ok(checkoutService.verifySslCommerzPayment(claims.userId(), tranId, valId));
    }

    @GetMapping("/payments")
    public ResponseEntity<List<PaymentHistoryDto>> getPayments(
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
        return ResponseEntity.ok(checkoutService.getPaymentHistory(effectiveStudentId));
    }

    @PostMapping("/funnel-event")
    public ResponseEntity<FunnelEvent> trackEvent(
            @RequestBody Map<String, Object> payload,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        Long requestedUserId = payload.get("userId") != null ? Long.valueOf(payload.get("userId").toString()) : null;
        if (requestedUserId != null) {
            SecurityUtils.requireSelf(claims, requestedUserId);
        }
        Long courseId = payload.get("courseId") != null ? Long.valueOf(payload.get("courseId").toString()) : null;
        String eventType = payload.get("eventType") != null ? payload.get("eventType").toString() : "";
        return ResponseEntity.ok(checkoutService.recordFunnelEvent(claims.userId(), courseId, eventType));
    }
}
