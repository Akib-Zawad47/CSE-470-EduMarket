package com.team.edumarket.controller;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Payment Gateway health endpoint.
 * Direct client access to /intents and /authorize is intentionally blocked (in SecurityConfig and below);
 * checkout intents and tokenized authorizations are executed server-side via CheckoutService and PaymentGatewayService.
 */
@RestController
@RequestMapping("/api/v1/payment-gateway")
public class PaymentGatewayController {

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "CONNECTED",
                "provider", "EduMarket Tokenized Sandbox Gateway",
                "mode", "TOKENIZED_SANDBOX",
                "supportedMethods", List.of("Card", "bKash", "Nagad", "Rocket"),
                "sslCommerzStatus", "DISABLED_PENDING_IPN_VERIFICATION",
                "timestamp", Instant.now().toString()
        ));
    }

    @PostMapping("/intents")
    public ResponseEntity<Map<String, Object>> blockedIntents() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "error", "Direct payment intent creation is disabled. Use /api/v1/checkout/gateway/intent."
        ));
    }

    @PostMapping("/authorize")
    public ResponseEntity<Map<String, Object>> blockedAuthorize() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "error", "Direct payment authorization is disabled. Use /api/v1/checkout/process."
        ));
    }
}
