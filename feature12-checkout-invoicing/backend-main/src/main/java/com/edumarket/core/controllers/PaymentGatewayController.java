package com.edumarket.core.controllers;

import com.edumarket.core.dto.PaymentDetailsDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Payment Gateway REST API (/api/v1/payment-gateway) providing health checks,
 * Payment Intent creation, and card/mobile-wallet (bKash, Nagad, Rocket) authorization.
 */
@RestController
@RequestMapping("/api/v1/payment-gateway")
@CrossOrigin(originPatterns = "*")
public class PaymentGatewayController {

    private record IntentRecord(
            String intentId,
            String clientSecret,
            BigDecimal amount,
            String currency,
            String paymentMethod,
            String status,
            Instant createdAt
    ) {}

    private final Map<String, IntentRecord> intents = new ConcurrentHashMap<>();

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "CONNECTED",
                "provider", "EduMarket Payment Gateway API",
                "mode", "SANDBOX_REST_API",
                "supportedMethods", List.of("Card", "bKash", "Nagad", "Rocket"),
                "timestamp", Instant.now().toString()
        ));
    }

    @PostMapping("/intents")
    public ResponseEntity<Map<String, Object>> createIntent(@RequestBody Map<String, Object> body) {
        BigDecimal amount = parseAmount(body.get("amount"));
        String currency = body.get("currency") != null ? body.get("currency").toString() : "USD";
        String paymentMethod = body.get("paymentMethod") != null ? body.get("paymentMethod").toString() : "Card";

        String intentId = "pi_em_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String clientSecret = intentId + "_secret_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        IntentRecord record = new IntentRecord(
                intentId, clientSecret, amount, currency, paymentMethod, "REQUIRES_CONFIRMATION", Instant.now()
        );
        intents.put(intentId, record);

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "success", true,
                "intentId", intentId,
                "clientSecret", clientSecret,
                "provider", "EduMarket Payment Gateway API",
                "status", record.status(),
                "amount", amount,
                "currency", currency,
                "message", "Payment intent initialized via Gateway REST API."
        ));
    }

    @PostMapping("/authorize")
    public ResponseEntity<Map<String, Object>> authorize(@RequestBody Map<String, Object> body) {
        String rawMethod = body.get("paymentMethod") != null ? body.get("paymentMethod").toString() : "";
        String intentId = body.get("intentId") != null ? body.get("intentId").toString() : null;
        if (intentId == null || intentId.isBlank()) {
            intentId = "pi_em_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        }

        String method = normalizeMethod(rawMethod);
        if (method == null) {
            return ResponseEntity.ok(Map.of(
                    "inputValid", false,
                    "validationErrors", List.of("Unsupported payment method. Choose Card, bKash, Nagad, or Rocket."),
                    "approved", false,
                    "normalizedMethod", rawMethod,
                    "maskedSource", "",
                    "transactionRef", "",
                    "intentId", intentId,
                    "gatewayProvider", "EduMarket Payment Gateway API",
                    "message", "Invalid payment method"
            ));
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> detailsMap = body.get("paymentDetails") instanceof Map<?, ?> m
                ? (Map<String, Object>) m
                : Map.of();

        PaymentDetailsDto details = toDetailsDto(detailsMap);
        if ("Card".equals(method)) {
            return ResponseEntity.ok(authorizeCard(details, intentId));
        }
        return ResponseEntity.ok(authorizeMobileWallet(method, details, intentId));
    }

    private Map<String, Object> authorizeCard(PaymentDetailsDto details, String intentId) {
        List<String> errors = new ArrayList<>();
        String holder = trim(details.getCardholderName());
        String digits = trim(details.getCardNumber()).replaceAll("[\\s-]+", "");
        String expiry = trim(details.getExpiry());
        String cvc = trim(details.getCvc());

        if (holder.length() < 2) {
            errors.add("Cardholder name is required.");
        }
        if (!digits.matches("\\d{13,19}") || !passesLuhn(digits)) {
            errors.add("Enter a valid 13-19 digit credit or debit card number.");
        }
        if (!isValidExpiry(expiry)) {
            errors.add("Card expiry must be in MM/YY format and not expired.");
        }
        if (!cvc.matches("\\d{3,4}")) {
            errors.add("Card CVC must be 3 or 4 digits.");
        }

        if (!errors.isEmpty()) {
            return validationFailure("Card", errors, intentId, "Card validation failed");
        }

        String last4 = digits.substring(digits.length() - 4);
        String masked = "Card ending in **** " + last4;
        String txRef = generateRef("CARD");

        if (details.isSimulateFailure() || digits.endsWith("0002")) {
            updateIntentStatus(intentId, "DECLINED");
            return Map.of(
                    "inputValid", true,
                    "validationErrors", List.of(),
                    "approved", false,
                    "normalizedMethod", "Card",
                    "maskedSource", masked,
                    "transactionRef", txRef,
                    "intentId", intentId,
                    "gatewayProvider", "EduMarket Payment Gateway API",
                    "message", "Payment declined by issuing bank (insufficient funds or test decline card)."
            );
        }

        updateIntentStatus(intentId, "SUCCEEDED");
        return Map.of(
                "inputValid", true,
                "validationErrors", List.of(),
                "approved", true,
                "normalizedMethod", "Card",
                "maskedSource", masked,
                "transactionRef", txRef,
                "intentId", intentId,
                "gatewayProvider", "EduMarket Payment Gateway API",
                "message", "Card payment authorized via EduMarket Payment Gateway API."
        );
    }

    private Map<String, Object> authorizeMobileWallet(String method, PaymentDetailsDto details, String intentId) {
        List<String> errors = new ArrayList<>();
        String phone = trim(details.getWalletPhone()).replaceAll("[\\s-]+", "");
        String pin = trim(details.getWalletPin());

        if (!phone.matches("^01[3-9]\\d{8}$")) {
            errors.add(method + " account number must be a valid 11-digit mobile number (e.g., 01712345678).");
        }
        if (!pin.matches("\\d{4,6}")) {
            errors.add(method + " PIN/OTP must be 4 to 6 digits.");
        }

        if (!errors.isEmpty()) {
            return validationFailure(method, errors, intentId, method + " validation failed");
        }

        String masked = method + " (" + phone.substring(0, 3) + "****" + phone.substring(7) + ")";
        String txRef = generateRef(method.toUpperCase(Locale.ROOT));

        if (details.isSimulateFailure() || phone.endsWith("0000")) {
            updateIntentStatus(intentId, "DECLINED");
            return Map.of(
                    "inputValid", true,
                    "validationErrors", List.of(),
                    "approved", false,
                    "normalizedMethod", method,
                    "maskedSource", masked,
                    "transactionRef", txRef,
                    "intentId", intentId,
                    "gatewayProvider", "EduMarket Payment Gateway API",
                    "message", method + " gateway rejected the transaction (balance/PIN verification failed)."
            );
        }

        updateIntentStatus(intentId, "SUCCEEDED");
        return Map.of(
                "inputValid", true,
                "validationErrors", List.of(),
                "approved", true,
                "normalizedMethod", method,
                "maskedSource", masked,
                "transactionRef", txRef,
                "intentId", intentId,
                "gatewayProvider", "EduMarket Payment Gateway API",
                "message", method + " payment authorized via EduMarket Payment Gateway API."
        );
    }

    private Map<String, Object> validationFailure(
            String method, List<String> errors, String intentId, String message
    ) {
        return Map.of(
                "inputValid", false,
                "validationErrors", errors,
                "approved", false,
                "normalizedMethod", method,
                "maskedSource", "",
                "transactionRef", "",
                "intentId", intentId,
                "gatewayProvider", "EduMarket Payment Gateway API",
                "message", message
        );
    }

    private void updateIntentStatus(String intentId, String newStatus) {
        IntentRecord existing = intents.get(intentId);
        if (existing != null) {
            intents.put(intentId, new IntentRecord(
                    existing.intentId(), existing.clientSecret(), existing.amount(),
                    existing.currency(), existing.paymentMethod(), newStatus, existing.createdAt()
            ));
        }
    }

    private PaymentDetailsDto toDetailsDto(Map<String, Object> map) {
        PaymentDetailsDto dto = new PaymentDetailsDto();
        dto.setCardholderName(str(map.get("cardholderName")));
        dto.setCardNumber(str(map.get("cardNumber")));
        dto.setExpiry(str(map.get("expiry")));
        dto.setCvc(str(map.get("cvc")));
        dto.setWalletPhone(str(map.get("walletPhone")));
        dto.setWalletPin(str(map.get("walletPin")));
        Object sim = map.get("simulateFailure");
        dto.setSimulateFailure(sim instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(sim)));
        return dto;
    }

    private BigDecimal parseAmount(Object raw) {
        if (raw == null) return BigDecimal.ZERO;
        try {
            return new BigDecimal(raw.toString());
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private String normalizeMethod(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "card", "credit_card", "debit_card" -> "Card";
            case "bkash" -> "bKash";
            case "nagad" -> "Nagad";
            case "rocket" -> "Rocket";
            default -> null;
        };
    }

    private boolean isValidExpiry(String expiry) {
        if (!expiry.matches("^(0[1-9]|1[0-2])/\\d{2}$")) return false;
        String[] parts = expiry.split("/");
        int month = Integer.parseInt(parts[0]);
        int year = 2000 + Integer.parseInt(parts[1]);
        return !YearMonth.of(year, month).isBefore(YearMonth.now());
    }

    private boolean passesLuhn(String digits) {
        int sum = 0;
        boolean alternate = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int n = digits.charAt(i) - '0';
            if (alternate) {
                n *= 2;
                if (n > 9) n -= 9;
            }
            sum += n;
            alternate = !alternate;
        }
        return sum % 10 == 0;
    }

    private String generateRef(String prefix) {
        return "TXN-" + prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private String str(Object o) {
        return o == null ? "" : o.toString();
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
