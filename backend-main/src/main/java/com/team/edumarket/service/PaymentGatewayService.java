package com.team.edumarket.service;

import com.team.edumarket.dto.GatewayStatusDto;
import com.team.edumarket.dto.PaymentDetailsDto;
import com.team.edumarket.dto.PaymentIntentResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Payment Gateway service using server-managed credentials, tokenized payment confirmation,
 * price-snapshot verification, zero-balance settlement, and verified SSLCommerz IPN validation.
 *
 * Security invariants:
 *  - Never accepts gateway secret keys from clients or query parameters.
 *  - Never accepts or processes raw card PANs, CVC codes, or mobile-wallet PINs.
 *  - Never marks an SSLCommerz payment PAID on session creation; settlement happens ONLY after
 *    server-side Order Validation API verification confirms status, tran_id, currency, and exact amount.
 *  - External HTTP calls run outside database transactions; sandbox intents run in-process (no loopback HTTP).
 */
@Service
public class PaymentGatewayService {

    private static final String STRIPE_BASE = "https://api.stripe.com/v1";
    private static final String SSLCOMMERZ_SANDBOX_INIT = "https://sandbox.sslcommerz.com/gwprocess/v4/api.php";
    private static final String SSLCOMMERZ_LIVE_INIT = "https://securepay.sslcommerz.com/gwprocess/v4/api.php";
    private static final String SSLCOMMERZ_SANDBOX_VALIDATE = "https://sandbox.sslcommerz.com/validator/api/validationserverAPI.php";
    private static final String SSLCOMMERZ_LIVE_VALIDATE = "https://securepay.sslcommerz.com/validator/api/validationserverAPI.php";
    private static final Pattern RAW_PAN_PATTERN = Pattern.compile(".*\\b\\d{13,19}\\b.*");
    private static final String SSLCOMMERZ_DISABLED_MSG =
            "SSLCommerz is temporarily disabled pending verified server-side IPN/callback validation. "
                    + "Payments cannot be marked PAID on session creation.";

    private record SandboxIntent(
            String intentId,
            String clientSecret,
            BigDecimal amount,
            String currency,
            String paymentMethod,
            String status,
            Instant createdAt
    ) {}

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

    public record SslCommerzVerificationResult(
            boolean verified,
            String status,
            String bankTranId,
            String cardType,
            String message
    ) {}

    public record HttpCallResponse(int statusCode, String body) {}

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final Map<String, SandboxIntent> sandboxIntents = new ConcurrentHashMap<>();
    private final Map<String, Map<Long, BigDecimal>> intentPriceSnapshots = new ConcurrentHashMap<>();

    @Value("${payment.gateway.provider:AUTO}")
    private String configuredProvider = "AUTO";

    @Value("${payment.stripe.secret-key:}")
    private String configuredStripeKey = "";

    @Value("${payment.sslcommerz.enabled:false}")
    private boolean sslCommerzEnabled = false;

    @Value("${payment.sslcommerz.sandbox:true}")
    private boolean sslCommerzSandbox = true;

    @Value("${payment.sslcommerz.store-id:}")
    private String sslCommerzStoreId = "";

    @Value("${payment.sslcommerz.store-passwd:}")
    private String sslCommerzStorePasswd = "";

    @Value("${payment.sslcommerz.ipn-url:http://localhost:8080/api/v1/checkout/sslcommerz/ipn}")
    private String sslCommerzIpnUrl = "http://localhost:8080/api/v1/checkout/sslcommerz/ipn";

    @Value("${payment.sslcommerz.success-url:http://localhost:5173/checkout?sslStatus=success}")
    private String sslCommerzSuccessUrl = "http://localhost:5173/checkout?sslStatus=success";

    @Value("${payment.sslcommerz.fail-url:http://localhost:5173/checkout?sslStatus=failed}")
    private String sslCommerzFailUrl = "http://localhost:5173/checkout?sslStatus=failed";

    @Value("${payment.sslcommerz.cancel-url:http://localhost:5173/checkout?sslStatus=cancelled}")
    private String sslCommerzCancelUrl = "http://localhost:5173/checkout?sslStatus=cancelled";

    public PaymentGatewayService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(8))
                .build();
    }

    public boolean isSslCommerzReady() {
        return sslCommerzEnabled && !isBlank(sslCommerzStoreId) && !isBlank(sslCommerzStorePasswd);
    }

    /**
     * Configures SSLCommerz settings (used for server configuration and unit tests).
     */
    void configureSslCommerz(boolean enabled, boolean sandbox, String storeId, String storePasswd) {
        this.sslCommerzEnabled = enabled;
        this.sslCommerzSandbox = sandbox;
        this.sslCommerzStoreId = storeId == null ? "" : storeId;
        this.sslCommerzStorePasswd = storePasswd == null ? "" : storePasswd;
    }

    public GatewayStatusDto checkGatewayStatus(String providerOverride) {
        String requested = normalizeProviderRequest(providerOverride);
        long start = System.currentTimeMillis();

        if ("SSLCOMMERZ".equals(requested)) {
            if (!isSslCommerzReady()) {
                return new GatewayStatusDto(
                        false,
                        "SSLCommerz (Disabled)",
                        "DISABLED_PENDING_IPN",
                        "server-managed",
                        System.currentTimeMillis() - start,
                        List.of(),
                        SSLCOMMERZ_DISABLED_MSG
                );
            }
            return new GatewayStatusDto(
                    true,
                    "SSLCommerz Hosted Redirect (" + (sslCommerzSandbox ? "Sandbox" : "Live") + ")",
                    "SSLCOMMERZ_REDIRECT_IPN",
                    sslCommerzSandbox ? SSLCOMMERZ_SANDBOX_INIT : SSLCOMMERZ_LIVE_INIT,
                    System.currentTimeMillis() - start,
                    List.of("Card", "bKash", "Nagad", "Rocket"),
                    "SSLCommerz redirect + server-side Order Validation API IPN is configured."
            );
        }

        String provider = resolveProvider(requested, "Card");
        if ("STRIPE".equals(provider)) {
            if (isBlank(configuredStripeKey)) {
                return new GatewayStatusDto(
                        false,
                        "Stripe Sandbox API",
                        "STRIPE_API",
                        STRIPE_BASE + "/payment_intents",
                        System.currentTimeMillis() - start,
                        List.of("Card"),
                        "STRIPE_SECRET_KEY is not configured in server environment variables."
                );
            }
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(STRIPE_BASE + "/balance"))
                        .timeout(Duration.ofSeconds(8))
                        .header("Authorization", "Bearer " + configuredStripeKey.trim())
                        .GET()
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                long ms = System.currentTimeMillis() - start;
                if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                    return new GatewayStatusDto(true, "Stripe Sandbox API", "STRIPE_API",
                            STRIPE_BASE + "/payment_intents", ms, List.of("Card"),
                            "Connected to Stripe REST API using server-managed credentials.");
                }
                return new GatewayStatusDto(false, "Stripe Sandbox API", "STRIPE_API",
                        STRIPE_BASE + "/payment_intents", ms, List.of("Card"),
                        "Stripe API returned HTTP " + resp.statusCode() + ". Verify server STRIPE_SECRET_KEY.");
            } catch (Exception ex) {
                long ms = System.currentTimeMillis() - start;
                return new GatewayStatusDto(false, "Stripe Sandbox API", "STRIPE_API",
                        STRIPE_BASE + "/payment_intents", ms, List.of("Card"),
                        "Failed to reach Stripe API: " + ex.getMessage());
            }
        }

        return new GatewayStatusDto(
                true,
                "EduMarket Tokenized Sandbox Gateway",
                "TOKENIZED_SANDBOX",
                "in-process",
                System.currentTimeMillis() - start,
                List.of("Card", "bKash", "Nagad", "Rocket"),
                "Connected to EduMarket Tokenized Sandbox Gateway (server-managed)."
        );
    }

    public PaymentIntentResponse createPaymentIntent(
            BigDecimal amount,
            String rawMethod,
            String customerName,
            String customerEmail,
            String providerOverride
    ) {
        return createPaymentIntent(amount, rawMethod, customerName, customerEmail, providerOverride, Map.of());
    }

    public PaymentIntentResponse createPaymentIntent(
            BigDecimal amount,
            String rawMethod,
            String customerName,
            String customerEmail,
            String providerOverride,
            Map<Long, BigDecimal> coursePriceSnapshots
    ) {
        BigDecimal safeAmount = amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        long start = System.currentTimeMillis();

        // $0 checkouts (100% covered by promotions and/or reward points) settle without external gateway minimums
        if (safeAmount.compareTo(BigDecimal.ZERO) == 0) {
            String method = normalizeMethod(rawMethod);
            String effectiveMethod = method != null ? method : "Zero-Balance";
            PaymentIntentResponse zeroIntent = createZeroBalanceIntent(effectiveMethod, start);
            recordPriceSnapshot(zeroIntent.intentId(), coursePriceSnapshots);
            return zeroIntent;
        }

        String method = normalizeMethod(rawMethod);
        if (method == null) {
            return new PaymentIntentResponse(false, null, null, "Payment Gateway", "INVALID_METHOD",
                    safeAmount, "BDT", null, 0L, "Unsupported payment method. Choose Card, bKash, Nagad, or Rocket.");
        }

        String requested = normalizeProviderRequest(providerOverride);
        if ("SSLCOMMERZ".equals(requested)) {
            if (!isSslCommerzReady()) {
                return new PaymentIntentResponse(
                        false, null, null, "SSLCommerz (Disabled)", "DISABLED",
                        safeAmount, "BDT", null, 0L, SSLCOMMERZ_DISABLED_MSG
                );
            }
            String tranId = "SSL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 14).toUpperCase(Locale.ROOT);
            PaymentIntentResponse sslResp = createSslCommerzRedirectSession(
                    safeAmount, "BDT", tranId, customerName, customerEmail, "EduMarket Course Enrollment"
            );
            if (sslResp.success() && sslResp.intentId() != null) {
                recordPriceSnapshot(sslResp.intentId(), coursePriceSnapshots);
            }
            return sslResp;
        }

        String provider = resolveProvider(requested, method);
        PaymentIntentResponse response = "STRIPE".equals(provider)
                ? createStripePaymentIntent(safeAmount, start)
                : createSandboxIntent(safeAmount, method, start);
        if (response.success() && response.intentId() != null) {
            recordPriceSnapshot(response.intentId(), coursePriceSnapshots);
        }
        return response;
    }

    /**
     * Initiates a hosted SSLCommerz redirect session.
     * IMPORTANT: This NEVER marks a payment PAID. It returns status PENDING_REDIRECT and a GatewayPageURL.
     */
    public PaymentIntentResponse createSslCommerzRedirectSession(
            BigDecimal amount,
            String currency,
            String tranId,
            String customerName,
            String customerEmail,
            String productName
    ) {
        long start = System.currentTimeMillis();
        BigDecimal safeAmount = amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        String effectiveCurrency = isBlank(currency) ? "BDT" : currency.trim().toUpperCase(Locale.ROOT);

        if (!isSslCommerzReady()) {
            return new PaymentIntentResponse(
                    false, null, null, "SSLCommerz (Disabled)", "DISABLED",
                    safeAmount, effectiveCurrency, null, 0L, SSLCOMMERZ_DISABLED_MSG
            );
        }

        String initEndpoint = sslCommerzSandbox ? SSLCOMMERZ_SANDBOX_INIT : SSLCOMMERZ_LIVE_INIT;
        Map<String, String> params = new LinkedHashMap<>();
        params.put("store_id", sslCommerzStoreId.trim());
        params.put("store_passwd", sslCommerzStorePasswd.trim());
        params.put("total_amount", safeAmount.toPlainString());
        params.put("currency", effectiveCurrency);
        params.put("tran_id", tranId);
        params.put("success_url", sslCommerzSuccessUrl);
        params.put("fail_url", sslCommerzFailUrl);
        params.put("cancel_url", sslCommerzCancelUrl);
        params.put("ipn_url", sslCommerzIpnUrl);
        params.put("product_name", firstNonBlank(productName, "EduMarket Course Enrollment"));
        params.put("product_category", "Education");
        params.put("product_profile", "non-physical-goods");
        params.put("shipping_method", "NO");
        params.put("cus_name", firstNonBlank(customerName, "EduMarket Student"));
        params.put("cus_email", firstNonBlank(customerEmail, "student@edumarket.local"));
        params.put("cus_add1", "Online");
        params.put("cus_city", "Dhaka");
        params.put("cus_country", "Bangladesh");
        params.put("cus_phone", "01700000000");

        try {
            HttpCallResponse resp = sendFormPost(URI.create(initEndpoint), params);
            long ms = System.currentTimeMillis() - start;
            JsonNode json = objectMapper.readTree(resp.body());
            String apiStatus = json.path("status").asText("");
            String gatewayPageUrl = json.path("GatewayPageURL").asText("");
            if (resp.statusCode() >= 200 && resp.statusCode() < 300
                    && "SUCCESS".equalsIgnoreCase(apiStatus)
                    && !gatewayPageUrl.isBlank()) {
                return new PaymentIntentResponse(
                        true,
                        tranId,
                        null,
                        "SSLCommerz Hosted Redirect",
                        "PENDING_REDIRECT",
                        safeAmount,
                        effectiveCurrency,
                        gatewayPageUrl,
                        ms,
                        "SSLCommerz session created. Complete payment on SSLCommerz; enrollment activates only after verified server-side IPN validation."
                );
            }
            String err = json.path("failedreason").asText("SSLCommerz rejected session initialization.");
            return new PaymentIntentResponse(false, tranId, null, "SSLCommerz Hosted Redirect", "FAILED",
                    safeAmount, effectiveCurrency, null, ms, err);
        } catch (Exception ex) {
            return new PaymentIntentResponse(false, tranId, null, "SSLCommerz Hosted Redirect", "ERROR",
                    safeAmount, effectiveCurrency, null, System.currentTimeMillis() - start,
                    "SSLCommerz connection error: " + ex.getMessage());
        }
    }

    /**
     * Performs authoritative server-side verification against the SSLCommerz Order Validation API.
     * Strictly verifies status (VALID/VALIDATED), tran_id, currency, and exact 2-decimal amount.
     */
    public SslCommerzVerificationResult verifySslCommerzValidation(
            String expectedTranId,
            String valId,
            BigDecimal expectedAmount,
            String expectedCurrency
    ) {
        if (!isSslCommerzReady()) {
            return new SslCommerzVerificationResult(false, "DISABLED", null, null, SSLCOMMERZ_DISABLED_MSG);
        }
        if (isBlank(expectedTranId) || isBlank(valId)) {
            return new SslCommerzVerificationResult(false, "INVALID_INPUT", null, null,
                    "Both tran_id and val_id are required for SSLCommerz verification.");
        }
        if (expectedAmount == null || expectedAmount.compareTo(BigDecimal.ZERO) < 0) {
            return new SslCommerzVerificationResult(false, "INVALID_AMOUNT", null, null,
                    "Expected amount is invalid.");
        }

        String validateBase = sslCommerzSandbox ? SSLCOMMERZ_SANDBOX_VALIDATE : SSLCOMMERZ_LIVE_VALIDATE;
        String query = formEncode(Map.of(
                "val_id", valId.trim(),
                "store_id", sslCommerzStoreId.trim(),
                "store_passwd", sslCommerzStorePasswd.trim(),
                "format", "json"
        ));
        URI uri = URI.create(validateBase + "?" + query);

        try {
            HttpCallResponse resp = sendGet(uri);
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                return new SslCommerzVerificationResult(false, "HTTP_ERROR", null, null,
                        "SSLCommerz Order Validation API returned HTTP " + resp.statusCode() + ".");
            }

            JsonNode json = objectMapper.readTree(resp.body());
            String status = json.path("status").asText("");
            String returnedTranId = json.path("tran_id").asText("");
            String bankTranId = json.path("bank_tran_id").asText("");
            String cardType = json.path("card_type").asText("");
            String returnedCurrency = firstNonBlank(json.path("currency_type").asText(""), json.path("currency").asText(""));
            String rawAmount = firstNonBlank(json.path("currency_amount").asText(""), json.path("amount").asText(""));

            if (!"VALID".equalsIgnoreCase(status) && !"VALIDATED".equalsIgnoreCase(status)) {
                return new SslCommerzVerificationResult(false, status.isBlank() ? "INVALID" : status,
                        bankTranId, cardType, "SSLCommerz validation status was not VALID/VALIDATED: " + status);
            }
            if (!expectedTranId.trim().equals(returnedTranId.trim())) {
                return new SslCommerzVerificationResult(false, "TRAN_ID_MISMATCH", bankTranId, cardType,
                        "SSLCommerz tran_id mismatch.");
            }

            String targetCurrency = isBlank(expectedCurrency) ? "BDT" : expectedCurrency.trim().toUpperCase(Locale.ROOT);
            if (!returnedCurrency.isBlank() && !targetCurrency.equalsIgnoreCase(returnedCurrency)) {
                return new SslCommerzVerificationResult(false, "CURRENCY_MISMATCH", bankTranId, cardType,
                        "SSLCommerz currency mismatch: expected " + targetCurrency + " but received " + returnedCurrency + ".");
            }

            BigDecimal validatedAmount;
            try {
                validatedAmount = new BigDecimal(rawAmount).setScale(2, RoundingMode.HALF_UP);
            } catch (Exception parseEx) {
                return new SslCommerzVerificationResult(false, "AMOUNT_PARSE_ERROR", bankTranId, cardType,
                        "SSLCommerz returned unparseable amount.");
            }
            BigDecimal expectedScaled = expectedAmount.setScale(2, RoundingMode.HALF_UP);
            if (validatedAmount.compareTo(expectedScaled) != 0) {
                return new SslCommerzVerificationResult(false, "AMOUNT_MISMATCH", bankTranId, cardType,
                        "SSLCommerz amount mismatch: expected " + expectedScaled + " but validated " + validatedAmount + ".");
            }

            return new SslCommerzVerificationResult(
                    true,
                    status.toUpperCase(Locale.ROOT),
                    bankTranId,
                    cardType,
                    "SSLCommerz transaction verified via Order Validation API."
            );
        } catch (Exception ex) {
            return new SslCommerzVerificationResult(false, "ERROR", null, null,
                    "SSLCommerz verification call failed: " + ex.getMessage());
        }
    }

    /**
     * Verifies that the course prices at checkout match the price snapshot captured when the intent was created.
     * Prevents concurrent Admin staged-revision promotions from creating an invoice/authorization mismatch.
     */
    public boolean verifyPriceSnapshot(String intentId, Map<Long, BigDecimal> currentCoursePrices) {
        if (isBlank(intentId)) {
            return true;
        }
        Map<Long, BigDecimal> snapshot = intentPriceSnapshots.get(intentId.trim());
        if (snapshot == null || snapshot.isEmpty()) {
            return true;
        }
        if (currentCoursePrices == null || snapshot.size() != currentCoursePrices.size()) {
            return false;
        }
        for (Map.Entry<Long, BigDecimal> entry : snapshot.entrySet()) {
            BigDecimal current = currentCoursePrices.get(entry.getKey());
            if (current == null || current.setScale(2, RoundingMode.HALF_UP).compareTo(entry.getValue()) != 0) {
                return false;
            }
        }
        return true;
    }

    public GatewayResult authorize(
            String rawMethod,
            PaymentDetailsDto details,
            BigDecimal amount,
            String studentName,
            String studentEmail
    ) {
        PaymentDetailsDto safeDetails = details != null ? details : new PaymentDetailsDto();
        BigDecimal safeAmount = amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        // $0 checkouts settle cleanly without calling external gateway APIs (avoids Stripe/SSLCommerz minimum-charge errors)
        if (safeAmount.compareTo(BigDecimal.ZERO) == 0) {
            String method = normalizeMethod(rawMethod);
            String effectiveMethod = method != null ? method : "Zero-Balance";
            String intentId = firstNonBlank(safeDetails.getIntentId(), "");
            if (!intentId.isBlank()) {
                SandboxIntent existing = sandboxIntents.get(intentId);
                if (existing != null) {
                    if (!"ZERO_BALANCE_READY".equals(existing.status()) && !"REQUIRES_CONFIRMATION".equals(existing.status())) {
                        return new GatewayResult(false,
                                List.of("Zero-balance payment intent has already been processed (" + existing.status() + ")."),
                                false, effectiveMethod, null, null,
                                "Duplicate zero-balance settlement blocked",
                                "Zero-Balance Settlement", intentId);
                    }
                    if (existing.amount().compareTo(BigDecimal.ZERO) != 0) {
                        return new GatewayResult(false,
                                List.of("Payment intent amount mismatch. Please re-initialize checkout."),
                                false, effectiveMethod, null, null,
                                "Payment amount verification failed",
                                "Zero-Balance Settlement", intentId);
                    }
                    updateSandboxIntent(intentId, "SUCCEEDED");
                }
            }
            String txRef = "TXN-ZERO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
            return new GatewayResult(
                    true,
                    List.of(),
                    true,
                    effectiveMethod,
                    "Covered by Promotions / Reward Points",
                    txRef,
                    "Zero-balance checkout settled without external gateway charge.",
                    "Zero-Balance Settlement",
                    intentId.isBlank() ? null : intentId
            );
        }

        String method = normalizeMethod(rawMethod);
        if (method == null) {
            return new GatewayResult(false,
                    List.of("Unsupported payment method. Choose Card, bKash, Nagad, or Rocket."),
                    false, rawMethod, null, null, "Invalid payment method",
                    "EduMarket Tokenized Sandbox Gateway", safeDetails.getIntentId());
        }

        String requested = normalizeProviderRequest(safeDetails.getGatewayProvider());
        if ("SSLCOMMERZ".equals(requested)) {
            return new GatewayResult(
                    true,
                    List.of(),
                    false,
                    method,
                    maskSource(method, safeDetails),
                    firstNonBlank(safeDetails.getIntentId(), "SSL-PENDING"),
                    isSslCommerzReady()
                            ? "SSLCommerz payments cannot be directly authorized without server-side IPN Order Validation."
                            : SSLCOMMERZ_DISABLED_MSG,
                    isSslCommerzReady() ? "SSLCommerz Hosted Redirect" : "SSLCommerz (Disabled)",
                    safeDetails.getIntentId()
            );
        }

        List<String> validationErrors = validateTokenizedDetails(method, safeDetails);
        if (!validationErrors.isEmpty()) {
            return new GatewayResult(
                    false,
                    validationErrors,
                    false,
                    method,
                    null,
                    null,
                    "Payment details validation failed",
                    "EduMarket Tokenized Sandbox Gateway",
                    safeDetails.getIntentId()
            );
        }

        String provider = resolveProvider(requested, method);
        if ("STRIPE".equals(provider)) {
            return authorizeViaStripeApi(safeDetails, safeAmount);
        }
        return authorizeViaSandboxGateway(method, safeDetails, safeAmount);
    }

    public boolean isSslCommerzRequested(String providerOverride) {
        return "SSLCOMMERZ".equals(normalizeProviderRequest(providerOverride));
    }

    protected HttpCallResponse sendFormPost(URI uri, Map<String, String> params) throws Exception {
        String form = formEncode(params);
        HttpRequest req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(12))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        return new HttpCallResponse(resp.statusCode(), resp.body());
    }

    protected HttpCallResponse sendGet(URI uri) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(12))
                .GET()
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        return new HttpCallResponse(resp.statusCode(), resp.body());
    }

    private void recordPriceSnapshot(String intentId, Map<Long, BigDecimal> coursePriceSnapshots) {
        if (isBlank(intentId) || coursePriceSnapshots == null || coursePriceSnapshots.isEmpty()) {
            return;
        }
        Map<Long, BigDecimal> normalized = new LinkedHashMap<>();
        coursePriceSnapshots.forEach((courseId, price) -> {
            if (courseId != null && price != null) {
                normalized.put(courseId, price.setScale(2, RoundingMode.HALF_UP));
            }
        });
        if (!normalized.isEmpty()) {
            intentPriceSnapshots.put(intentId.trim(), Collections.unmodifiableMap(normalized));
        }
    }

    private PaymentIntentResponse createZeroBalanceIntent(String method, long start) {
        String intentId = "pi_zero_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        SandboxIntent record = new SandboxIntent(
                intentId, null, zero, "BDT", method, "ZERO_BALANCE_READY", Instant.now()
        );
        sandboxIntents.put(intentId, record);
        return new PaymentIntentResponse(
                true,
                intentId,
                null,
                "Zero-Balance Settlement",
                record.status(),
                zero,
                "BDT",
                null,
                System.currentTimeMillis() - start,
                "Net payable is ৳0.00 (BDT). No external payment charge required."
        );
    }

    private PaymentIntentResponse createStripePaymentIntent(BigDecimal amount, long start) {
        if (isBlank(configuredStripeKey)) {
            return new PaymentIntentResponse(false, null, null, "Stripe Sandbox API", "MISCONFIGURED",
                    amount, "USD", null, 0L, "STRIPE_SECRET_KEY is not configured on the server.");
        }
        long cents = amount.max(new BigDecimal("0.50"))
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
        try {
            String form = formEncode(Map.of(
                    "amount", String.valueOf(cents),
                    "currency", "usd",
                    "payment_method_types[]", "card"
            ));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(STRIPE_BASE + "/payment_intents"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + configuredStripeKey.trim())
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

    private PaymentIntentResponse createSandboxIntent(BigDecimal amount, String method, long start) {
        String intentId = "pi_em_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String clientSecret = intentId + "_secret_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        BigDecimal safeAmount = amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        SandboxIntent record = new SandboxIntent(
                intentId, clientSecret, safeAmount, "BDT", method, "REQUIRES_CONFIRMATION", Instant.now()
        );
        sandboxIntents.put(intentId, record);

        return new PaymentIntentResponse(
                true,
                intentId,
                clientSecret,
                "EduMarket Tokenized Sandbox Gateway",
                record.status(),
                safeAmount,
                "BDT",
                null,
                System.currentTimeMillis() - start,
                "Tokenized sandbox payment intent created."
        );
    }

    private GatewayResult authorizeViaStripeApi(PaymentDetailsDto details, BigDecimal amount) {
        if (isBlank(configuredStripeKey)) {
            return new GatewayResult(true, List.of(), false, "Card", maskSource("Card", details),
                    "STRIPE-MISCONFIGURED",
                    "STRIPE_SECRET_KEY is not configured on the server.",
                    "Stripe Sandbox API", details.getIntentId());
        }

        String token = trim(details.getPaymentToken());
        String masked = maskSource("Card", details);
        boolean shouldDecline = details.isSimulateFailure() || token.toLowerCase(Locale.ROOT).contains("decline");
        String stripePm = shouldDecline
                ? "pm_card_chargeDeclined"
                : (token.startsWith("pm_") ? token : "pm_card_visa");
        long cents = amount.max(new BigDecimal("0.50"))
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();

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
                    .header("Authorization", "Bearer " + configuredStripeKey.trim())
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            JsonNode json = objectMapper.readTree(resp.body());

            if (resp.statusCode() >= 200 && resp.statusCode() < 300
                    && "succeeded".equalsIgnoreCase(json.path("status").asText())) {
                String intentId = json.path("id").asText();
                return new GatewayResult(true, List.of(), true, "Card", masked, intentId,
                        "Tokenized card payment authorized via Stripe Sandbox API.",
                        "Stripe Sandbox API", intentId);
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

    private GatewayResult authorizeViaSandboxGateway(String method, PaymentDetailsDto details, BigDecimal amount) {
        String intentId = firstNonBlank(details.getIntentId(), "");
        if (intentId.isBlank()) {
            return new GatewayResult(false,
                    List.of("Missing verified payment intent ID. Initialize a payment intent before confirming checkout."),
                    false, method, null, null,
                    "Missing payment intent",
                    "EduMarket Tokenized Sandbox Gateway", null);
        }

        SandboxIntent existing = sandboxIntents.get(intentId);
        if (existing == null) {
            return new GatewayResult(false,
                    List.of("Payment intent not found or expired. Please restart checkout."),
                    false, method, null, null,
                    "Unknown payment intent",
                    "EduMarket Tokenized Sandbox Gateway", intentId);
        }

        if (!"REQUIRES_CONFIRMATION".equals(existing.status())) {
            return new GatewayResult(false,
                    List.of("Payment intent has already been processed (" + existing.status() + ")."),
                    false, method, null, null,
                    "Duplicate payment intent confirmation blocked",
                    "EduMarket Tokenized Sandbox Gateway", intentId);
        }

        BigDecimal expectedAmount = amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        if (existing.amount().compareTo(expectedAmount) != 0) {
            return new GatewayResult(false,
                    List.of("Payment intent amount mismatch. Please re-initialize checkout."),
                    false, method, null, null,
                    "Payment amount verification failed",
                    "EduMarket Tokenized Sandbox Gateway", intentId);
        }

        String token = trim(details.getPaymentToken());
        String masked = maskSource(method, details);
        String txRef = "TXN-" + method.toUpperCase(Locale.ROOT) + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);

        if (details.isSimulateFailure() || token.toLowerCase(Locale.ROOT).contains("decline")) {
            updateSandboxIntent(intentId, "DECLINED");
            return new GatewayResult(true, List.of(), false, method, masked, txRef,
                    method + " payment declined by sandbox gateway.",
                    "EduMarket Tokenized Sandbox Gateway", intentId);
        }

        updateSandboxIntent(intentId, "SUCCEEDED");
        return new GatewayResult(true, List.of(), true, method, masked, txRef,
                method + " payment authorized via EduMarket Tokenized Sandbox Gateway.",
                "EduMarket Tokenized Sandbox Gateway", intentId);
    }

    private void updateSandboxIntent(String intentId, String newStatus) {
        SandboxIntent existing = sandboxIntents.get(intentId);
        if (existing != null) {
            sandboxIntents.put(intentId, new SandboxIntent(
                    existing.intentId(), existing.clientSecret(), existing.amount(),
                    existing.currency(), existing.paymentMethod(), newStatus, existing.createdAt()
            ));
        }
    }

    private List<String> validateTokenizedDetails(String method, PaymentDetailsDto details) {
        List<String> errors = new ArrayList<>();
        String payerName = trim(details.getPayerName());
        String token = trim(details.getPaymentToken());
        String walletHint = trim(details.getWalletAccountHint());

        if (payerName.length() < 2) {
            errors.add("Payer name is required.");
        }
        if (token.isEmpty()) {
            errors.add("A gateway payment token is required (raw card numbers and wallet PINs are not accepted).");
        } else if (RAW_PAN_PATTERN.matcher(token.replaceAll("[\\s-]+", "")).matches()) {
            errors.add("Raw card numbers cannot be transmitted to EduMarket. Use a tokenized gateway payment token.");
        } else if (!token.matches("^(tok_|pm_)[A-Za-z0-9_-]{6,80}$")) {
            errors.add("Invalid payment token format. Expected a tokenized reference (e.g. tok_sandbox_...).");
        }

        if (!"Card".equals(method) && !walletHint.isEmpty() && !walletHint.matches("^[0-9*\\-+\\s]{4,16}$")) {
            errors.add(method + " account reference format is invalid.");
        }
        return errors;
    }

    private String resolveProvider(String requestedUpper, String method) {
        if ("STRIPE".equals(requestedUpper) && "Card".equals(method)) {
            return "STRIPE";
        }
        if ("AUTO".equals(requestedUpper) && "Card".equals(method) && !isBlank(configuredStripeKey)) {
            return "STRIPE";
        }
        return "SANDBOX";
    }

    private String normalizeProviderRequest(String providerOverride) {
        String requested = firstNonBlank(providerOverride, configuredProvider);
        return requested.isBlank() ? "AUTO" : requested.trim().toUpperCase(Locale.ROOT);
    }

    private String maskSource(String method, PaymentDetailsDto details) {
        String token = trim(details.getPaymentToken());
        String suffix = token.length() >= 4 ? token.substring(token.length() - 4) : "tok";
        if ("Card".equals(method)) {
            return "Tokenized Card (..." + suffix + ")";
        }
        String hint = trim(details.getWalletAccountHint());
        if (hint.length() >= 4) {
            return method + " Token (****" + hint.substring(hint.length() - 4) + ")";
        }
        return method + " Token (..." + suffix + ")";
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

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        return b == null ? "" : b.trim();
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
