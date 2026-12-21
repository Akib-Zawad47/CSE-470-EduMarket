package com.edumarket.core.models;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Feature 14: one "broadcast" = one announcement (new course, live session,
 * discount or general) addressed to a group of students.
 * Table: notification_broadcasts (see Resources/Database/feature14-notifications.sql)
 */
@Entity
@Table(name = "notification_broadcasts")
public class NotificationBroadcast {

    public static final String NEW_COURSE = "NEW_COURSE";
    public static final String LIVE_SESSION = "LIVE_SESSION";
    public static final String DISCOUNT = "DISCOUNT";
    public static final String ANNOUNCEMENT = "ANNOUNCEMENT";

    public static final String SCHEDULED = "SCHEDULED";
    public static final String SENDING = "SENDING";
    public static final String SENT = "SENT";
    public static final String FAILED = "FAILED";
    public static final String CANCELLED = "CANCELLED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "broadcast_id")
    private Long broadcastId;

    @Column(name = "type", nullable = false)
    private String type;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "message", nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "course_id")
    private Long courseId;

    @Column(name = "promotion_id")
    private Long promotionId;

    @Column(name = "segment_id")
    private Long segmentId;

    @Column(name = "interest_field")
    private String interestField;

    @Column(name = "session_time")
    private LocalDateTime sessionTime;

    @Column(name = "send_email", nullable = false)
    private boolean sendEmail = true;

    @Column(name = "status", nullable = false)
    private String status = SCHEDULED;

    @Column(name = "scheduled_at", nullable = false)
    private LocalDateTime scheduledAt;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "recipients_count", nullable = false)
    private int recipientsCount;

    @Column(name = "emails_sent", nullable = false)
    private int emailsSent;

    @Column(name = "emails_failed", nullable = false)
    private int emailsFailed;

    @Column(name = "source_type")
    private String sourceType;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public Long getBroadcastId() { return broadcastId; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }
    public Long getPromotionId() { return promotionId; }
    public void setPromotionId(Long promotionId) { this.promotionId = promotionId; }
    public Long getSegmentId() { return segmentId; }
    public void setSegmentId(Long segmentId) { this.segmentId = segmentId; }
    public String getInterestField() { return interestField; }
    public void setInterestField(String interestField) { this.interestField = interestField; }
    public LocalDateTime getSessionTime() { return sessionTime; }
    public void setSessionTime(LocalDateTime sessionTime) { this.sessionTime = sessionTime; }
    public boolean isSendEmail() { return sendEmail; }
    public void setSendEmail(boolean sendEmail) { this.sendEmail = sendEmail; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(LocalDateTime scheduledAt) { this.scheduledAt = scheduledAt; }
    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }
    public int getRecipientsCount() { return recipientsCount; }
    public void setRecipientsCount(int recipientsCount) { this.recipientsCount = recipientsCount; }
    public int getEmailsSent() { return emailsSent; }
    public void setEmailsSent(int emailsSent) { this.emailsSent = emailsSent; }
    public int getEmailsFailed() { return emailsFailed; }
    public void setEmailsFailed(int emailsFailed) { this.emailsFailed = emailsFailed; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public Long getSourceId() { return sourceId; }
    public void setSourceId(Long sourceId) { this.sourceId = sourceId; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
