package com.edumarket.core.services;

import com.edumarket.core.models.NotificationBroadcast;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Sends one broadcast e-mail through the Brevo e-mail web API (https://www.brevo.com, free plan:
 * 300 e-mails/day). It only uses classes that ship with Java, so no extra Maven dependency is needed.
 *
 * Turned on only when MAIL_ENABLED=true AND BREVO_API_KEY AND MAIL_FROM are set.
 * Otherwise isEnabled() is false and broadcasts create in-app notifications only.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final URI BREVO_URL = URI.create("https://api.brevo.com/v3/smtp/email");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE, d MMM yyyy 'at' HH:mm");

    private final ObjectMapper json;
    private final boolean enabled;
    private final String apiKey;
    private final String from;
    private final String fromName;
    private final String siteUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public EmailService(ObjectMapper json,
                        @Value("${edumarket.mail.enabled}") boolean enabled,
                        @Value("${edumarket.mail.api-key}") String apiKey,
                        @Value("${edumarket.mail.from}") String from,
                        @Value("${edumarket.mail.from-name}") String fromName,
                        @Value("${edumarket.site-url}") String siteUrl) {
        this.json = json;
        this.enabled = enabled;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.from = from == null ? "" : from.trim();
        this.fromName = fromName;
        this.siteUrl = siteUrl;
    }

    public boolean isEnabled() {
        return enabled && !apiKey.isEmpty() && !from.isEmpty();
    }

    /** @return true if the e-mail service accepted the message, false if it failed (never throws). */
    public boolean send(AudienceService.Recipient to, NotificationBroadcast b) {
        if (!isEnabled() || to.email() == null || to.email().isBlank()) {
            return false;
        }
        try {
            Map<String, Object> payload = Map.of(
                    "sender", Map.of("name", fromName, "email", from),
                    "to", List.of(Map.of("email", to.email(), "name", to.name() == null ? to.email() : to.name())),
                    "subject", "[EduMarket] " + b.getTitle(),
                    "textContent", buildBody(to, b));

            HttpRequest request = HttpRequest.newBuilder(BREVO_URL)
                    .timeout(Duration.ofSeconds(15))
                    .header("api-key", apiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 == 2) {
                return true;
            }
            // Never log the API key; the response body is the provider's own error text.
            log.warn("E-mail to {} was rejected (HTTP {}): {}", to.email(), response.statusCode(), shorten(response.body()));
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            log.warn("E-mail to {} failed: {}", to.email(), e.getMessage());
            return false;
        }
    }

    private String buildBody(AudienceService.Recipient to, NotificationBroadcast b) {
        StringBuilder sb = new StringBuilder();
        sb.append("Hi ").append(to.name() == null ? "there" : to.name()).append(",\n\n");
        sb.append(b.getMessage()).append("\n");
        if (b.getSessionTime() != null) {
            sb.append("\nWhen: ").append(b.getSessionTime().format(WHEN)).append("\n");
        }
        sb.append("\nOpen EduMarket: ").append(siteUrl).append("\n\n");
        sb.append("-- The EduMarket Team\n");
        return sb.toString();
    }

    private static String shorten(String s) {
        if (s == null) return "";
        return s.length() <= 200 ? s : s.substring(0, 200) + "...";
    }
}
