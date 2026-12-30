package com.team.edumarket.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * RFC 7519 HS256 JWT token issuer and validator.
 * Uses Jackson ObjectMapper for strict JSON serialization/parsing and constant-time HMAC verification.
 */
@Service
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);
    private static final String HMAC_ALG = "HmacSHA256";
    private static final int MIN_SECRET_BYTES = 32;
    private static final Set<String> FORBIDDEN_PLACEHOLDERS = Set.of(
            "change-me-in-production-edumarket-secret-key",
            "replace_with_a_long_random_secret",
            "secret",
            "changeme"
    );
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final byte[] secretBytes;
    private final long ttlSeconds;
    private final ObjectMapper objectMapper;

    @Autowired
    public TokenService(
            @Value("${app.security.token-secret:}") String secret,
            @Value("${app.security.token-ttl-seconds:86400}") long ttlSeconds,
            @Value("${app.security.require-configured-secret:false}") boolean requireConfiguredSecret,
            ObjectMapper objectMapper
    ) {
        this.secretBytes = resolveSecretBytes(secret, requireConfiguredSecret);
        this.ttlSeconds = ttlSeconds > 0 ? ttlSeconds : 86400;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    public TokenService(String secret, long ttlSeconds) {
        this(secret, ttlSeconds, true, new ObjectMapper());
    }

    private byte[] resolveSecretBytes(String secret, boolean requireConfiguredSecret) {
        String trimmed = secret == null ? "" : secret.trim();
        if (trimmed.isEmpty()) {
            if (requireConfiguredSecret) {
                throw new IllegalStateException(
                        "APP_SECURITY_TOKEN_SECRET must be configured with at least 32 bytes."
                );
            }
            byte[] ephemeral = new byte[MIN_SECRET_BYTES];
            new SecureRandom().nextBytes(ephemeral);
            log.warn("APP_SECURITY_TOKEN_SECRET is not set. Generated an ephemeral 256-bit signing key for this process; "
                    + "set APP_SECURITY_TOKEN_SECRET (32+ chars) in production so tokens persist across restarts.");
            return ephemeral;
        }

        if (FORBIDDEN_PLACEHOLDERS.contains(trimmed.toLowerCase())) {
            throw new IllegalStateException(
                    "APP_SECURITY_TOKEN_SECRET uses a disallowed placeholder value. Configure a strong random secret."
            );
        }

        byte[] raw = trimmed.getBytes(StandardCharsets.UTF_8);
        if (raw.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "APP_SECURITY_TOKEN_SECRET must be at least 32 bytes (256 bits) long."
            );
        }
        return raw;
    }

    public String generateToken(Long userId, String email, String role) {
        return generateToken(userId, email, role, 0);
    }

    public String generateToken(Long userId, String email, String role, int tokenVersion) {
        long now = Instant.now().getEpochSecond();
        long exp = now + ttlSeconds;

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "HS256");
        header.put("typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("uid", userId);
        payload.put("sub", email);
        payload.put("role", role);
        payload.put("ver", tokenVersion);
        payload.put("iat", now);
        payload.put("exp", exp);
        payload.put("jti", UUID.randomUUID().toString());

        try {
            String headerB64 = base64UrlEncode(objectMapper.writeValueAsBytes(header));
            String payloadB64 = base64UrlEncode(objectMapper.writeValueAsBytes(payload));
            String signingInput = headerB64 + "." + payloadB64;
            String sigB64 = sign(signingInput);
            return signingInput + "." + sigB64;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate JWT token", ex);
        }
    }

    public TokenClaims parseAndValidate(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        String headerB64 = parts[0];
        String payloadB64 = parts[1];
        String providedSig = parts[2];

        String signingInput = headerB64 + "." + payloadB64;
        String expectedSig = sign(signingInput);

        if (!MessageDigest.isEqual(
                providedSig.getBytes(StandardCharsets.UTF_8),
                expectedSig.getBytes(StandardCharsets.UTF_8)
        )) {
            return null;
        }

        try {
            byte[] headerBytes = Base64.getUrlDecoder().decode(headerB64);
            Map<String, Object> header = objectMapper.readValue(headerBytes, MAP_TYPE);
            if (!"HS256".equals(header.get("alg")) || !"JWT".equals(header.get("typ"))) {
                return null;
            }

            byte[] payloadBytes = Base64.getUrlDecoder().decode(payloadB64);
            Map<String, Object> payload = objectMapper.readValue(payloadBytes, MAP_TYPE);

            Long exp = toLong(payload.get("exp"));
            Long userId = toLong(payload.get("uid"));
            Long ver = toLong(payload.get("ver"));
            String email = payload.get("sub") instanceof String s ? s : null;
            String role = payload.get("role") instanceof String s ? s : null;

            if (exp == null || userId == null || ver == null || email == null || email.isBlank() || role == null || role.isBlank()) {
                return null;
            }
            if (Instant.now().getEpochSecond() >= exp) {
                return null;
            }
            return new TokenClaims(userId, email, role, ver.intValue(), exp);
        } catch (Exception ex) {
            return null;
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return base64UrlEncode(raw);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign token", ex);
        }
    }

    private String base64UrlEncode(byte[] raw) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    private Long toLong(Object val) {
        if (val instanceof Number n) {
            return n.longValue();
        }
        return null;
    }

    public record TokenClaims(Long userId, String email, String role, int tokenVersion, long expiresAtEpochSecond) {}
}
