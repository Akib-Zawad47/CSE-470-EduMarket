package com.edumarket.core.models;

import java.time.LocalDateTime;

/**
 * JSON body for creating (or previewing) a broadcast.
 * Audience priority: segmentId > interestField > courseId (related students) > all students.
 */
public record BroadcastRequest(
        String type,               // NEW_COURSE | LIVE_SESSION | DISCOUNT | ANNOUNCEMENT
        String title,
        String message,
        Long courseId,             // optional
        Long promotionId,          // optional (DISCOUNT)
        Long segmentId,            // optional
        String interestField,      // optional, e.g. "Python"
        LocalDateTime sessionTime, // required for LIVE_SESSION
        LocalDateTime scheduledAt, // optional; null = now
        Boolean sendEmail,         // default true
        Boolean sendNow,           // true = dispatch immediately
        Long createdBy             // optional admin user id
) {
}
