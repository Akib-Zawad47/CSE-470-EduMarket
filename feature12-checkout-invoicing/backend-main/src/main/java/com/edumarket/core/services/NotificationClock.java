package com.edumarket.core.services;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * "Now" in the configured time zone (edumarket.timezone, default Asia/Dhaka).
 * A cloud server usually runs in UTC, so using LocalDateTime.now() directly would make
 * "schedule for 10:00" fire 6 hours off for users in Bangladesh.
 */
@Component
public class NotificationClock {

    private final ZoneId zone;

    public NotificationClock(@Value("${edumarket.timezone}") String zoneId) {
        this.zone = ZoneId.of(zoneId);
    }

    public LocalDateTime now() {
        return LocalDateTime.now(zone);
    }
}
