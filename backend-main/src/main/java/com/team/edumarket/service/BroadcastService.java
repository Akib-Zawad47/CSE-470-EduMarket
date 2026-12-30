package com.team.edumarket.service;

import com.team.edumarket.dto.BroadcastRequest;
import com.team.edumarket.model.Notification;
import com.team.edumarket.model.NotificationBroadcast;
import com.team.edumarket.repository.NotificationBroadcastRepository;
import com.team.edumarket.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Creates broadcasts and runs the background dispatcher that delivers them.
 *
 * Delivery of one broadcast:
 *   1. claim it (SCHEDULED -> SENDING, atomic, so it can never be sent twice)
 *   2. work out the audience (AudienceService)
 *   3. save one in-app notification per student (existing `notifications` table)
 *   4. send e-mails if enabled
 *   5. record the totals and mark it SENT (or FAILED)
 */
@Service
public class BroadcastService {

    private static final Logger log = LoggerFactory.getLogger(BroadcastService.class);
    private static final Set<String> TYPES = Set.of(
            NotificationBroadcast.NEW_COURSE, NotificationBroadcast.LIVE_SESSION,
            NotificationBroadcast.DISCOUNT, NotificationBroadcast.ANNOUNCEMENT);

    private final NotificationBroadcastRepository broadcasts;
    private final NotificationRepository notifications;
    private final AudienceService audience;
    private final EmailService email;
    private final NotificationClock clock;
    private final NamedParameterJdbcTemplate jdbc;

    public BroadcastService(NotificationBroadcastRepository broadcasts,
                            NotificationRepository notifications,
                            AudienceService audience,
                            EmailService email,
                            NotificationClock clock,
                            NamedParameterJdbcTemplate jdbc) {
        this.broadcasts = broadcasts;
        this.notifications = notifications;
        this.audience = audience;
        this.email = email;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------ create / read / cancel

    /** Validates the request and builds an UNSAVED broadcast (also used for audience preview). */
    public NotificationBroadcast build(BroadcastRequest r) {
        if (r == null) throw new IllegalArgumentException("Request body is required.");

        String type = r.type() == null ? "" : r.type().trim().toUpperCase();
        if (!TYPES.contains(type)) {
            throw new IllegalArgumentException("type must be one of NEW_COURSE, LIVE_SESSION, DISCOUNT, ANNOUNCEMENT.");
        }
        String title = r.title() == null ? "" : r.title().trim();
        if (title.isEmpty() || title.length() > 200) {
            throw new IllegalArgumentException("title is required (max 200 characters).");
        }
        String message = r.message() == null ? "" : r.message().trim();
        if (message.isEmpty()) {
            throw new IllegalArgumentException("message is required.");
        }
        String interest = r.interestField() == null ? "" : r.interestField().trim();
        if (interest.length() > 100) {
            throw new IllegalArgumentException("interestField is too long (max 100 characters).");
        }
        if (NotificationBroadcast.LIVE_SESSION.equals(type) && r.sessionTime() == null) {
            throw new IllegalArgumentException("sessionTime is required for a LIVE_SESSION broadcast.");
        }

        requireExists("courses", "course_id", r.courseId(), "courseId");
        requireExists("promotions", "promotion_id", r.promotionId(), "promotionId");
        requireExists("segments", "segment_id", r.segmentId(), "segmentId");
        requireExists("users", "user_id", r.createdBy(), "createdBy");

        NotificationBroadcast b = new NotificationBroadcast();
        b.setType(type);
        b.setTitle(title);
        b.setMessage(message);
        b.setCourseId(r.courseId());
        b.setPromotionId(r.promotionId());
        b.setSegmentId(r.segmentId());
        b.setInterestField(interest.isEmpty() ? null : interest);
        b.setSessionTime(NotificationBroadcast.LIVE_SESSION.equals(type) ? r.sessionTime() : null);
        b.setSendEmail(r.sendEmail() == null || r.sendEmail());
        b.setCreatedBy(r.createdBy());
        return b;
    }

    /** Saves a new broadcast. With sendNow (or no time given) it is delivered right away. */
    public NotificationBroadcast create(BroadcastRequest r) {
        NotificationBroadcast b = build(r);
        LocalDateTime now = clock.now();
        boolean immediate = Boolean.TRUE.equals(r.sendNow()) || r.scheduledAt() == null;
        b.setScheduledAt(immediate || r.scheduledAt().isBefore(now) ? now : r.scheduledAt());
        b.setStatus(NotificationBroadcast.SCHEDULED);
        b.setCreatedAt(now);
        NotificationBroadcast saved = broadcasts.save(b);

        if (!b.getScheduledAt().isAfter(now)) {
            runDispatchInBackground();
        }
        return saved;
    }

    public List<NotificationBroadcast> list() {
        return broadcasts.findAllByOrderByCreatedAtDesc();
    }

    public NotificationBroadcast get(Long id) {
        return broadcasts.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Broadcast " + id + " not found."));
    }

    /** "Send now" for a broadcast that is still waiting for its scheduled time (atomic status guard). */
    public NotificationBroadcast sendNow(Long id) {
        NotificationBroadcast existing = get(id);
        int updated = broadcasts.scheduleNowIfScheduled(id, clock.now());
        if (updated != 1) {
            String latestStatus = broadcasts.findById(id)
                    .map(NotificationBroadcast::getStatus)
                    .orElse(existing.getStatus());
            throw new IllegalStateException(
                    "Only SCHEDULED broadcasts can be sent now (this one is " + latestStatus + ").");
        }
        runDispatchInBackground();
        return get(id);
    }

    public NotificationBroadcast cancel(Long id) {
        NotificationBroadcast b = get(id);
        if (broadcasts.transition(id, NotificationBroadcast.SCHEDULED, NotificationBroadcast.CANCELLED) != 1) {
            throw new IllegalStateException("Only SCHEDULED broadcasts can be cancelled (this one is " + get(id).getStatus() + ").");
        }
        return get(id);
    }

    // ------------------------------------------------------------------ background job

    /** Runs once when the server has started: anything left in SENDING was interrupted. */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterruptedJobs() {
        int n = broadcasts.failInterruptedJobs();
        if (n > 0) {
            log.warn("Marked {} interrupted broadcast(s) as FAILED after restart.", n);
        }
    }

    /** The scheduled job: delivers every broadcast whose time has come. */
    @Scheduled(fixedDelayString = "${edumarket.notifications.dispatch-ms}", initialDelay = 10_000)
    public void dispatchDue() {
        List<NotificationBroadcast> due = broadcasts
                .findByStatusAndScheduledAtLessThanEqualOrderByScheduledAtAsc(
                        NotificationBroadcast.SCHEDULED, clock.now());
        for (NotificationBroadcast b : due) {
            try {
                deliver(b);
            } catch (Exception e) {
                log.error("Broadcast {} failed unexpectedly", b.getBroadcastId(), e);
            }
        }
    }

    private void runDispatchInBackground() {
        CompletableFuture.runAsync(this::dispatchDue);
    }

    private void deliver(NotificationBroadcast b) {
        // Step 1: claim. If someone cancelled it or another thread took it, stop here.
        if (broadcasts.transition(b.getBroadcastId(), NotificationBroadcast.SCHEDULED, NotificationBroadcast.SENDING) != 1) {
            return;
        }
        try {
            // Step 2: audience
            List<AudienceService.Recipient> people = audience.resolve(b);

            // Step 3: in-app notifications
            LocalDateTime now = clock.now();
            List<Notification> rows = new ArrayList<>(people.size());
            for (AudienceService.Recipient p : people) {
                Notification n = new Notification();
                n.setUserId(p.userId());
                n.setSegmentId(b.getSegmentId());
                n.setTitle(b.getTitle());
                n.setMessage(b.getMessage());
                n.setRead(false);
                n.setCreatedAt(now);
                rows.add(n);
            }
            notifications.saveAll(rows);

            // Step 4: e-mails (one failure never stops the others)
            int sent = 0;
            int failed = 0;
            if (b.isSendEmail() && email.isEnabled()) {
                for (AudienceService.Recipient p : people) {
                    if (email.send(p, b)) sent++; else failed++;
                }
            } else if (b.isSendEmail()) {
                log.info("Broadcast {}: e-mail is disabled (MAIL_ENABLED is not true); {} in-app notification(s) created.",
                        b.getBroadcastId(), people.size());
            }

            // Step 5: record the result
            b.setRecipientsCount(people.size());
            b.setEmailsSent(sent);
            b.setEmailsFailed(failed);
            b.setSentAt(clock.now());
            b.setStatus(NotificationBroadcast.SENT);
        } catch (Exception e) {
            log.error("Delivery of broadcast {} failed", b.getBroadcastId(), e);
            b.setStatus(NotificationBroadcast.FAILED);
            b.setSentAt(clock.now());
        }
        broadcasts.save(b);
    }

    // ------------------------------------------------------------------ helpers

    private void requireExists(String table, String idColumn, Long id, String field) {
        if (id == null) return;
        // table / idColumn are fixed strings from this class, never user input
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + idColumn + " = :id",
                Map.of("id", id), Integer.class);
        if (n == null || n == 0) {
            throw new IllegalArgumentException(field + " " + id + " does not exist.");
        }
    }
}
