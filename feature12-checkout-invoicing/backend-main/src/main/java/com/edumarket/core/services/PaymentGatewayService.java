package com.edumarket.core.services;

import com.edumarket.core.dto.PaymentDetailsDto;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Simulates a payment gateway that validates Card and mobile wallet (bKash, Nagad, Rocket)
 * inputs and authorizes or declines transactions without persisting sensitive credentials.
 */
@Service
public class PaymentGatewayService {

    public record GatewayResult(
            boolean inputValid,
            List<String> validationErrors,
            boolean approved,
            String normalizedMethod,
            String maskedSource,
            String transactionRef,
            String message
    ) {}

    public GatewayResult authorize(String rawMethod, PaymentDetailsDto details) {
        List<String> errors = new ArrayList<>();
        String method = normalizeMethod(rawMethod);
        if (method == null) {
            errors.add("Unsupported payment method. Choose Card, bKash, Nagad, or Rocket.");
            return new GatewayResult(false, errors, false, rawMethod, null, null, "Invalid payment method");
        }

        PaymentDetailsDto safeDetails = details != null ? details : new PaymentDetailsDto();

        if ("Card".equals(method)) {
            return authorizeCard(safeDetails, errors);
        }
        return authorizeMobileWallet(method, safeDetails, errors);
    }

    private GatewayResult authorizeCard(PaymentDetailsDto details, List<String> errors) {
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
            return new GatewayResult(false, errors, false, "Card", null, null, "Card validation failed");
        }

        String last4 = digits.substring(digits.length() - 4);
        String masked = "Card ending in **** " + last4;
        String txRef = generateRef("CARD");

        if (details.isSimulateFailure() || digits.endsWith("0002")) {
            return new GatewayResult(
                    true, List.of(), false, "Card", masked, txRef,
                    "Payment declined by issuing bank (insufficient funds or test decline card)."
            );
        }

        return new GatewayResult(true, List.of(), true, "Card", masked, txRef, "Card payment authorized.");
    }

    private GatewayResult authorizeMobileWallet(String method, PaymentDetailsDto details, List<String> errors) {
        String phone = trim(details.getWalletPhone()).replaceAll("[\\s-]+", "");
        String pin = trim(details.getWalletPin());

        if (!phone.matches("^01[3-9]\\d{8}$")) {
            errors.add(method + " account number must be a valid 11-digit mobile number (e.g., 01712345678).");
        }
        if (!pin.matches("\\d{4,6}")) {
            errors.add(method + " PIN/OTP must be 4 to 6 digits.");
        }

        if (!errors.isEmpty()) {
            return new GatewayResult(false, errors, false, method, null, null, method + " validation failed");
        }

        String masked = method + " (" + phone.substring(0, 3) + "****" + phone.substring(7) + ")";
        String txRef = generateRef(method.toUpperCase(Locale.ROOT));

        if (details.isSimulateFailure() || phone.endsWith("0000")) {
            return new GatewayResult(
                    true, List.of(), false, method, masked, txRef,
                    method + " gateway rejected the transaction (balance/PIN verification failed)."
            );
        }

        return new GatewayResult(true, List.of(), true, method, masked, txRef, method + " payment authorized.");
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
        if (!expiry.matches("^(0[1-9]|1[0-2])/\\d{2}$")) {
            return false;
        }
        String[] parts = expiry.split("/");
        int month = Integer.parseInt(parts[0]);
        int year = 2000 + Integer.parseInt(parts[1]);
        YearMonth expMonth = YearMonth.of(year, month);
        return !expMonth.isBefore(YearMonth.now());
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

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
