package com.team.edumarket.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class TokenService {

    private static final String HMAC_ALG = "HmacSHA256";
    private final byte[] secretBytes;
    private final long ttlSeconds;

    public TokenService(
            @Value("${app.security.token-secret:change-me-in-production-edumarket-secret-key}") String secret,
            @Value("${app.security.token-ttl-seconds:86400}") long ttlSeconds
    ) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.ttlSeconds = ttlSeconds;
    }

    public String generateToken(Long userId, String email, String role) {
        long exp = Instant.now().getEpochSecond() + ttlSeconds;
        String payloadJson = String.format(
                "{\"uid\":%d,\"sub\":\"%s\",\"role\":\"%s\",\"exp\":%d}",
                userId,
                escapeJson(email),
                escapeJson(role),
                exp
        );
        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
        String sigB64 = sign(payloadB64);
        return payloadB64 + "." + sigB64;
    }

    public TokenClaims parseAndValidate(String token) {
        if (token == null || !token.contains(".")) {
            return null;
        }
        String[] parts = token.split("\\.", 2);
        if (parts.length != 2) {
            return null;
        }
        String payloadB64 = parts[0];
        String providedSig = parts[1];
        String expectedSig = sign(payloadB64);

        if (!MessageDigest.isEqual(
                providedSig.getBytes(StandardCharsets.UTF_8),
                expectedSig.getBytes(StandardCharsets.UTF_8)
        )) {
            return null;
        }

        try {
            String json = new String(Base64.getUrlDecoder().decode(payloadB64), StandardCharsets.UTF_8);
            Map<String, String> fields = parseFlatJson(json);
            long exp = Long.parseLong(fields.getOrDefault("exp", "0"));
            if (Instant.now().getEpochSecond() >= exp) {
                return null;
            }
            Long userId = Long.parseLong(fields.get("uid"));
            String email = fields.get("sub");
            String role = fields.get("role");
            if (email == null || role == null) {
                return null;
            }
            return new TokenClaims(userId, email, role, exp);
        } catch (Exception ex) {
            return null;
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign token", ex);
        }
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private Map<String, String> parseFlatJson(String json) {
        Map<String, String> map = new HashMap<>();
        String trimmed = json.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        for (String pair : trimmed.split(",")) {
            int idx = pair.indexOf(':');
            if (idx > 0) {
                String key = pair.substring(0, idx).trim().replace("\"", "");
                String val = pair.substring(idx + 1).trim();
                if (val.startsWith("\"") && val.endsWith("\"") && val.length() >= 2) {
                    val = val.substring(1, val.length() - 1);
                }
                map.put(key, val);
            }
        }
        return map;
    }

    public record TokenClaims(Long userId, String email, String role, long expiresAtEpochSecond) {}
}
