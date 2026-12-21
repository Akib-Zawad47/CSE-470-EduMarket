package com.edumarket.core.controllers;

import com.edumarket.core.dto.*;
import com.edumarket.core.models.FunnelEvent;
import com.edumarket.core.models.Promotion;
import com.edumarket.core.services.CheckoutService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/checkout")
@CrossOrigin(originPatterns = "*")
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

    @GetMapping("/students")
    public ResponseEntity<List<StudentSummaryDto>> getStudents() {
        return ResponseEntity.ok(checkoutService.getStudents());
    }

    @PostMapping("/preview")
    public ResponseEntity<CartPreviewResponse> previewCart(@RequestBody CartPreviewRequest request) {
        return ResponseEntity.ok(checkoutService.previewCart(request));
    }

    @GetMapping("/gateway/status")
    public ResponseEntity<GatewayStatusDto> getGatewayStatus(
            @RequestParam(required = false) String provider,
            @RequestParam(required = false) String stripeSecretKey,
            @RequestParam(required = false) String sslStoreId
    ) {
        return ResponseEntity.ok(checkoutService.checkGatewayStatus(provider, stripeSecretKey, sslStoreId));
    }

    @PostMapping("/gateway/intent")
    public ResponseEntity<PaymentIntentResponse> createPaymentIntent(
            @RequestBody PaymentIntentRequest request
    ) {
        return ResponseEntity.ok(checkoutService.createPaymentIntent(request));
    }

    @PostMapping("/process")
    public ResponseEntity<CheckoutResponse> processCheckout(@RequestBody CheckoutRequest request) {
        return ResponseEntity.ok(checkoutService.processCheckout(request));
    }

    @GetMapping("/payments")
    public ResponseEntity<List<PaymentHistoryDto>> getPayments(
            @RequestParam(required = false) Long studentId
    ) {
        return ResponseEntity.ok(checkoutService.getPaymentHistory(studentId));
    }

    @PostMapping("/funnel-event")
    public ResponseEntity<FunnelEvent> trackEvent(@RequestBody Map<String, Object> payload) {
        Long userId = payload.get("userId") != null ? Long.valueOf(payload.get("userId").toString()) : null;
        Long courseId = payload.get("courseId") != null ? Long.valueOf(payload.get("courseId").toString()) : null;
        String eventType = payload.get("eventType") != null ? payload.get("eventType").toString() : "";
        return ResponseEntity.ok(checkoutService.recordFunnelEvent(userId, courseId, eventType));
    }
}
