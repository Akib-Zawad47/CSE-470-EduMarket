package com.edumarket.core.services;

import com.edumarket.core.dto.GatewayStatusDto;
import com.edumarket.core.dto.PaymentDetailsDto;
import com.edumarket.core.dto.PaymentIntentResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.YearMonth;
import java.util.*;

/**
 * Payment Gateway API Client that connects over HTTP to:
 * 1) Stripe PaymentIntents REST API (when Stripe key is provided)
 * 2) SSLCommerz Sandbox REST API (when SSLCommerz store credentials are provided)
 * 3) EduMarket Payment Gateway REST API (/api/v1/payment-gateway or configured external URL)
 */
@Service
public class PaymentGatewayService {

    private static final String STRIPE_BASE = "https://api.stripe.com/v1";
    private static final String SSLCOMMERZ_INIT_URL = "https://sandbox.sslcommerz.com/gwprocess/v4/api.php";

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${server.port:8080}")
    private int serverPort;

    @Value("${payment.gateway.provider:AUTO}")
    private String configuredProvider;

    @Value("${payment.gateway.api-url:}")
    private String configuredGatewayApiUrl;

    @Value("${payment.stripe.secret-key:}")
    private String configuredStripeKey;

    @Value("${payment.sslcommerz.store-id:}")
    private String configuredSslStoreId;

    @Value("${payment.sslcommerz.store-passwd:}")
    private String configuredSslStorePasswd;

    public PaymentGatewayService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(8))
                .build();
    }

    public record GatewayResult(
            boolean inputValid,
            List<String> validationErrors,
            boolean approved,
            String normalizedMethod,
            String maskedSource,
            String transactionRef,
            String message,
            String gatewayProvider,
            String intentId
    ) {}

    public GatewayStatusDto checkGatewayStatus(String providerOverride, String stripeKeyOverride, String sslStoreIdOverride) {
        String provider = resolveProvider(providerOverride, "Card", stripeKeyOverride, sslStoreIdOverride, configuredSslStorePasswd);
        long start = System.currentTimeMillis();

        if ("STRIPE".equals(provider)) {
            String key = firstNonBlank(stripeKeyOverride, configuredStripeKey);
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(STRIPE_BASE + "/balance"))
                        .timeout(Duration.ofSeconds(8))
                        .header("Authorization", "Bearer " + key)
                        .GET()
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                long ms = System.currentTimeMillis() - start;
                if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                    return new GatewayStatusDto(true, "Stripe Sandbox API", "STRIPE_API",
                            STRIPE_BASE + "/payment_intents", ms, List.of("Card"),
                            "Connected to Stripe REST API.");
                }
                return new GatewayStatusDto(false, "Stripe Sandbox API", "STRIPE_API",
                        STRIPE_BASE + "/payment_intents", ms, List.of("Card"),
                        "Stripe API returned HTTP " + resp.statusCode() + ". Check your sk_test_... key.");
            } catch (Exception ex) {
                long ms = System.currentTimeMillis() - start;
                return new GatewayStatusDto(false, "Stripe Sandbox API", "STRIPE_API",
                        STRIPE_BASE + "/payment_intents", ms, List.of("Card"),
                        "Failed to reach Stripe API: " + ex.getMessage());
            }
        }

        if ("SSLCOMMERZ".equals(provider)) {
            return new GatewayStatusDto(true, "SSLCommerz Sandbox API", "SSLCOMMERZ_API",
                    SSLCOMMERZ_INIT_URL, System.currentTimeMillis() - start,
                    List.of("Card", "bKash", "Nagad", "Rocket"),
                    "SSLCommerz Sandbox API configured and ready.");
        }

        String baseUrl = resolveLocalGatewayBaseUrl();
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/health"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            long ms = System.currentTimeMillis() - start;
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                return new GatewayStatusDto(true, "EduMarket Payment Gateway API", "REST_API_SANDBOX",
                        baseUrl, ms, List.of("Card", "bKash", "Nagad", "Rocket"),
                        "Connected to Payment Gateway REST API.");
            }
            return new GatewayStatusDto(false, "EduMarket Payment Gateway API", "REST_API_SANDBOX",
                    baseUrl, ms, List.of("Card", "bKash", "Nagad", "Rocket"),
                    "Gateway API returned HTTP " + resp.statusCode());
        } catch (Exception ex) {
            long ms = System.currentTimeMillis() - start;
            return new GatewayStatusDto(false, "EduMarket Payment Gateway API", "REST_API_SANDBOX",
                    baseUrl, ms, List.of("Card", "bKash", "Nagad", "Rocket"),
                    "Gateway API unreachable: " + ex.getMessage());
        }
    }

    public PaymentIntentResponse createPaymentIntent(
            BigDecimal amount,
            String rawMethod,
            String customerName,
            String customerEmail,
            String providerOverride,
            String stripeKeyOverride,
            String sslStoreIdOverride,
            String sslStorePasswdOverride
    ) {
        String method = normalizeMethod(rawMethod);
        if (method == null) {
            method = "Card";
        }
        String provider = resolveProvider(providerOverride, method, stripeKeyOverride, sslStoreIdOverride, sslStorePasswdOverride);
        long start = System.currentTimeMillis();

        if ("STRIPE".equals(provider)) {
            return createStripePaymentIntent(amount, stripeKeyOverride, start);
        }
        if ("SSLCOMMERZ".equals(provider)) {
            return createSslCommerzSession(amount, customerName, customerEmail, sslStoreIdOverride, sslStorePasswdOverride, start);
        }
        return createGatewayRestIntent(amount, method, start);
    }

    public GatewayResult authorize(String rawMethod, PaymentDetailsDto details, BigDecimal amount,
                                   String studentName, String studentEmail) {
        PaymentDetailsDto safeDetails = details != null ? details : new PaymentDetailsDto();
        String method = normalizeMethod(rawMethod);
        if (method == null) {
            return new GatewayResult(false,
                    List.of("Unsupported payment method. Choose Card, bKash, Nagad, or Rocket."),
                    false, rawMethod, null, null, "Invalid payment method",
                    "EduMarket Payment Gateway API", safeDetails.getIntentId());
        }

        String provider = resolveProvider(
                safeDetails.getGatewayProvider(),
                method,
                safeDetails.getStripeSecretKey(),
                safeDetails.getSslStoreId(),
                safeDetails.getSslStorePasswd()
        );

        if ("STRIPE".equals(provider)) {
            return authorizeViaStripeApi(safeDetails, amount);
        }
        if ("SSLCOMMERZ".equals(provider)) {
            return authorizeViaSslCommerzApi(method, safeDetails, amount, studentName, studentEmail);
        }
        return authorizeViaRestGatewayApi(method, safeDetails, amount);
    }

    private PaymentIntentResponse createStripePaymentIntent(BigDecimal amount, String stripeKeyOverride, long start) {
        String key = firstNonBlank(stripeKeyOverride, configuredStripeKey);
        long cents = amount.max(BigDecimal.ONE).multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValue();
        try {
            String form = formEncode(Map.of(
                    "amount", String.valueOf(cents),
                    "currency", "usd",
                    "payment_method_types[]", "card"
            ));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(STRIPE_BASE + "/payment_intents"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + key)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            long ms = System.currentTimeMillis() - start;
            JsonNode json = objectMapper.readTree(resp.body());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                return new PaymentIntentResponse(
                        true,
                        json.path("id").asText(),
                        json.path("client_secret").asText(),
                        "Stripe Sandbox API",
                        json.path("status").asText("requires_confirmation"),
                        amount,
                        "USD",
                        null,
                        ms,
                        "Stripe PaymentIntent created."
                );
            }
            String errMsg = json.path("error").path("message").asText("Stripe PaymentIntent creation failed.");
            return new PaymentIntentResponse(false, null, null, "Stripe Sandbox API", "FAILED",
                    amount, "USD", null, ms, errMsg);
        } catch (Exception ex) {
            return new PaymentIntentResponse(false, null, null, "Stripe Sandbox API", "ERROR",
                    amount, "USD", null, System.currentTimeMillis() - start,
                    "Stripe API connection error: " + ex.getMessage());
        }
    }

    private PaymentIntentResponse createSslCommerzSession(
            BigDecimal amount, String customerName, String customerEmail,
            String storeIdOverride, String storePasswdOverride, long start
    ) {
        String storeId = firstNonBlank(storeIdOverride, configuredSslStoreId);
        String storePasswd = firstNonBlank(storePasswdOverride, configuredSslStorePasswd);
        String tranId = "EM-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase(Locale.ROOT);
        BigDecimal payable = amount.max(BigDecimal.TEN).setScale(2, RoundingMode.HALF_UP);

        try {
            Map<String, String> params = new LinkedHashMap<>();
            params.put("store_id", storeId);
            params.put("store_passwd", storePasswd);
            params.put("total_amount", payable.toPlainString());
            params.put("currency", "BDT");
            params.put("tran_id", tranId);
            params.put("success_url", "http://localhost:5173/invoices");
            params.put("fail_url", "http://localhost:5173/checkout");
            params.put("cancel_url", "http://localhost:5173/checkout");
            params.put("cus_name", firstNonBlank(customerName, "EduMarket Student"));
            params.put("cus_email", firstNonBlank(customerEmail, "student@edumarket.test"));
            params.put("cus_add1", "Dhaka");
            params.put("cus_city", "Dhaka");
            params.put("cus_country", "Bangladesh");
            params.put("cus_phone", "01712345678");
            params.put("shipping_method", "NO");
            params.put("product_name", "EduMarket Course Enrollment");
            params.put("product_category", "Education");
            params.put("product_profile", "non-physical-goods");

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(SSLCOMMERZ_INIT_URL))
                    .timeout(Duration.ofSeconds(12))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(formEncode(params)))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            long ms = System.currentTimeMillis() - start;
            JsonNode json = objectMapper.readTree(resp.body());
            if ("SUCCESS".equalsIgnoreCase(json.path("status").asText())) {
                return new PaymentIntentResponse(
                        true,
                        tranId,
                        json.path("sessionkey").asText(),
                        "SSLCommerz Sandbox API",
                        "SESSION_CREATED",
                        payable,
                        "BDT",
                        json.path("GatewayPageURL").asText(null),
                        ms,
                        "SSLCommerz sandbox session created."
                );
            }
            return new PaymentIntentResponse(false, tranId, null, "SSLCommerz Sandbox API", "FAILED",
                    payable, "BDT", null, ms,
                    json.path("failedreason").asText("SSLCommerz sandbox rejected session."));
        } catch (Exception ex) {
            return new PaymentIntentResponse(false, tranId, null, "SSLCommerz Sandbox API", "ERROR",
                    payable, "BDT", null, System.currentTimeMillis() - start,
                    "SSLCommerz API connection error: " + ex.getMessage());
        }
    }

    private PaymentIntentResponse createGatewayRestIntent(BigDecimal amount, String method, long start) {
        String baseUrl = resolveLocalGatewayBaseUrl();
        try {
            String jsonBody = objectMapper.writeValueAsString(Map.of(
                    "amount", amount,
                    "currency", "USD",
                    "paymentMethod", method
            ));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/intents"))
                    .timeout(Duration.ofSeconds(6))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            long ms = System.currentTimeMillis() - start;
            JsonNode json = objectMapper.readTree(resp.body());
            return new PaymentIntentResponse(
                    json.path("success").asBoolean(resp.statusCode() < 300),
                    json.path("intentId").asText(),
                    json.path("clientSecret").asText(),
                    json.path("provider").asText("EduMarket Payment Gateway API"),
                    json.path("status").asText("REQUIRES_CONFIRMATION"),
                    amount,
                    "USD",
                    null,
                    ms,
                    json.path("message").asText("Payment intent created.")
            );
        } catch (Exception ex) {
            return new PaymentIntentResponse(false, null, null, "EduMarket Payment Gateway API", "ERROR",
                    amount, "USD", null, System.currentTimeMillis() - start,
                    "Payment Gateway API error: " + ex.getMessage());
        }
    }

    private GatewayResult authorizeViaStripeApi(PaymentDetailsDto details, BigDecimal amount) {
        List<String> errors = validateCardDetails(details);
        if (!errors.isEmpty()) {
            return new GatewayResult(false, errors, false, "Card", null, null,
                    "Card validation failed", "Stripe Sandbox API", details.getIntentId());
        }

        String key = firstNonBlank(details.getStripeSecretKey(), configuredStripeKey);
        String digits = trim(details.getCardNumber()).replaceAll("[\\s-]+", "");
        String masked = "Card ending in **** " + digits.substring(digits.length() - 4);
        boolean shouldDecline = details.isSimulateFailure() || digits.endsWith("0002");
        String stripePm = shouldDecline ? "pm_card_chargeDeclined" : "pm_card_visa";
        long cents = amount.max(BigDecimal.ONE).multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValue();

        try {
            String form = formEncode(Map.of(
                    "amount", String.valueOf(cents),
                    "currency", "usd",
                    "payment_method", stripePm,
                    "confirm", "true",
                    "automatic_payment_methods[enabled]", "true",
                    "automatic_payment_methods[allow_redirects]", "never"
            ));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(STRIPE_BASE + "/payment_intents"))
                    .timeout(Duration.ofSeconds(12))
                    .header("Authorization", "Bearer " + key)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            JsonNode json = objectMapper.readTree(resp.body());

            if (resp.statusCode() >= 200 && resp.statusCode() < 300
                    && "succeeded".equalsIgnoreCase(json.path("status").asText())) {
                String intentId = json.path("id").asText();
                return new GatewayResult(true, List.of(), true, "Card", masked, intentId,
                        "Card payment authorized via Stripe Sandbox API.", "Stripe Sandbox API", intentId);
            }

            String errMsg = json.path("error").path("message").asText("Stripe declined the payment.");
            String failedId = json.path("error").path("payment_intent").path("id").asText(
                    firstNonBlank(details.getIntentId(), "STRIPE-DECLINED"));
            return new GatewayResult(true, List.of(), false, "Card", masked, failedId,
                    errMsg, "Stripe Sandbox API", failedId);
        } catch (Exception ex) {
            return new GatewayResult(true, List.of(), false, "Card", masked,
                    firstNonBlank(details.getIntentId(), "STRIPE-ERR"),
                    "Stripe API connection failed: " + ex.getMessage(),
                    "Stripe Sandbox API", details.getIntentId());
        }
    }

    private GatewayResult authorizeViaSslCommerzApi(
            String method, PaymentDetailsDto details, BigDecimal amount, String studentName, String studentEmail
    ) {
        List<String> errors = "Card".equals(method)
                ? validateCardDetails(details)
                : validateWalletDetails(method, details);
        if (!errors.isEmpty()) {
            return new GatewayResult(false, errors, false, method, null, null,
                    method + " validation failed", "SSLCommerz Sandbox API", details.getIntentId());
        }

        String masked = maskSource(method, details);
        if (details.isSimulateFailure()
                || ("Card".equals(method) && trim(details.getCardNumber()).replaceAll("[\\s-]+", "").endsWith("0002"))
                || (!"Card".equals(method) && trim(details.getWalletPhone()).replaceAll("[\\s-]+", "").endsWith("0000"))) {
            return new GatewayResult(true, List.of(), false, method, masked,
                    firstNonBlank(details.getIntentId(), "SSL-DECLINED"),
                    method + " payment declined by SSLCommerz Sandbox.",
                    "SSLCommerz Sandbox API", details.getIntentId());
        }

        PaymentIntentResponse session = createSslCommerzSession(
                amount, studentName, studentEmail,
                details.getSslStoreId(), details.getSslStorePasswd(), System.currentTimeMillis());

        if (session.success()) {
            return new GatewayResult(true, List.of(), true, method, masked, session.intentId(),
                    method + " payment authorized via SSLCommerz Sandbox API.",
                    "SSLCommerz Sandbox API", session.intentId());
        }

        return new GatewayResult(true, List.of(), false, method, masked,
                firstNonBlank(session.intentId(), "SSL-ERR"),
                session.message(), "SSLCommerz Sandbox API", session.intentId());
    }

    private GatewayResult authorizeViaRestGatewayApi(String method, PaymentDetailsDto details, BigDecimal amount) {
        String baseUrl = resolveLocalGatewayBaseUrl();
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("intentId", firstNonBlank(details.getIntentId(), ""));
            payload.put("paymentMethod", method);
            payload.put("amount", amount);
            payload.put("paymentDetails", details);

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/authorize"))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 400) {
                return new GatewayResult(true, List.of(), false, method, maskSource(method, details),
                        "GW-HTTP-" + resp.statusCode(),
                        "Payment Gateway API returned HTTP " + resp.statusCode(),
                        "EduMarket Payment Gateway API", details.getIntentId());
            }

            JsonNode json = objectMapper.readTree(resp.body());
            List<String> validationErrors = json.has("validationErrors") && json.get("validationErrors").isArray()
                    ? objectMapper.convertValue(json.get("validationErrors"), new TypeReference<>() {})
                    : List.of();

            return new GatewayResult(
                    json.path("inputValid").asBoolean(false),
                    validationErrors,
                    json.path("approved").asBoolean(false),
                    json.path("normalizedMethod").asText(method),
                    blankToNull(json.path("maskedSource").asText(null)),
                    blankToNull(json.path("transactionRef").asText(null)),
                    json.path("message").asText("Processed via Payment Gateway API."),
                    json.path("gatewayProvider").asText("EduMarket Payment Gateway API"),
                    blankToNull(json.path("intentId").asText(null))
            );
        } catch (Exception ex) {
            return new GatewayResult(true, List.of(), false, method, maskSource(method, details),
                    "GW-CONN-ERR",
                    "Unable to connect to Payment Gateway API at " + baseUrl + ": " + ex.getMessage(),
                    "EduMarket Payment Gateway API", details.getIntentId());
        }
    }

    private String resolveProvider(
            String providerOverride,
            String method,
            String stripeKeyOverride,
            String sslStoreIdOverride,
            String sslStorePasswdOverride
    ) {
        String requested = firstNonBlank(providerOverride, configuredProvider);
        String upper = requested == null ? "AUTO" : requested.trim().toUpperCase(Locale.ROOT);
        String stripeKey = firstNonBlank(stripeKeyOverride, configuredStripeKey);
        String sslId = firstNonBlank(sslStoreIdOverride, configuredSslStoreId);
        String sslPass = firstNonBlank(sslStorePasswdOverride, configuredSslStorePasswd);

        if ("STRIPE".equals(upper) && "Card".equals(method) && !stripeKey.isBlank()) {
            return "STRIPE";
        }
        if ("SSLCOMMERZ".equals(upper) && !sslId.isBlank() && !sslPass.isBlank()) {
            return "SSLCOMMERZ";
        }
        if ("AUTO".equals(upper)) {
            if ("Card".equals(method) && !stripeKey.isBlank()) {
                return "STRIPE";
            }
            if (!sslId.isBlank() && !sslPass.isBlank()) {
                return "SSLCOMMERZ";
            }
        }
        return "REST_API";
    }

    private String resolveLocalGatewayBaseUrl() {
        if (configuredGatewayApiUrl != null && !configuredGatewayApiUrl.isBlank()) {
            return configuredGatewayApiUrl.replaceAll("/+$", "");
        }
        return "http://localhost:" + serverPort + "/api/v1/payment-gateway";
    }

    private List<String> validateCardDetails(PaymentDetailsDto details) {
        List<String> errors = new ArrayList<>();
        String holder = trim(details.getCardholderName());
        String digits = trim(details.getCardNumber()).replaceAll("[\\s-]+", "");
        String expiry = trim(details.getExpiry());
        String cvc = trim(details.getCvc());

        if (holder.length() < 2) errors.add("Cardholder name is required.");
        if (!digits.matches("\\d{13,19}") || !passesLuhn(digits)) {
            errors.add("Enter a valid 13-19 digit credit or debit card number.");
        }
        if (!isValidExpiry(expiry)) errors.add("Card expiry must be in MM/YY format and not expired.");
        if (!cvc.matches("\\d{3,4}")) errors.add("Card CVC must be 3 or 4 digits.");
        return errors;
    }

    private List<String> validateWalletDetails(String method, PaymentDetailsDto details) {
        List<String> errors = new ArrayList<>();
        String phone = trim(details.getWalletPhone()).replaceAll("[\\s-]+", "");
        String pin = trim(details.getWalletPin());
        if (!phone.matches("^01[3-9]\\d{8}$")) {
            errors.add(method + " account number must be a valid 11-digit mobile number (e.g., 01712345678).");
        }
        if (!pin.matches("\\d{4,6}")) {
            errors.add(method + " PIN/OTP must be 4 to 6 digits.");
        }
        return errors;
    }

    private String maskSource(String method, PaymentDetailsDto details) {
        if ("Card".equals(method)) {
            String digits = trim(details.getCardNumber()).replaceAll("[\\s-]+", "");
            if (digits.length() >= 4) {
                return "Card ending in **** " + digits.substring(digits.length() - 4);
            }
            return "Card";
        }
        String phone = trim(details.getWalletPhone()).replaceAll("[\\s-]+", "");
        if (phone.length() >= 11) {
            return method + " (" + phone.substring(0, 3) + "****" + phone.substring(7) + ")";
        }
        return method;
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

    private String formEncode(Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8));
            sb.append('=');
            sb.append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        return b == null ? "" : b.trim();
    }

    private String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
