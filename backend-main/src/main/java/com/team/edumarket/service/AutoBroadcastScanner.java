package com.team.edumarket.service;

import com.team.edumarket.model.NotificationBroadcast;
import com.team.edumarket.repository.NotificationBroadcastRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * The "automated" part of Feature 14. A background job that, every few minutes, looks for
 *   - courses created in the last 24 hours, and
 *   - promotions that became active in the last 2 days,
 * and queues a broadcast for each one. The dispatcher in BroadcastService then delivers it.
 *
 * Each course / promotion is announced at most once (unique index on source_type + source_id).
 */
@Service
public class AutoBroadcastScanner {

    private static final Logger log = LoggerFactory.getLogger(AutoBroadcastScanner.class);

    static final String NEW_COURSES_SQL = """
            SELECT c.course_id, c.title, c.description
            FROM courses c
            WHERE c.approval_status = 'APPROVED'
              AND c.is_active = TRUE
              AND c.deleted_at IS NULL
              AND COALESCE(c.published_at, c.approved_at) IS NOT NULL
              AND COALESCE(c.published_at, c.approved_at) > now() - interval '24 hours'
              AND NOT EXISTS (SELECT 1 FROM notification_broadcasts nb
                              WHERE nb.source_type = 'COURSE' AND nb.source_id = c.course_id)
            ORDER BY c.course_id
            """;

    static final String NEW_PROMOTIONS_SQL = """
            SELECT p.promotion_id, p.course_id, p.coupon_code, p.expiry_date, c.title
            FROM promotions p JOIN courses c ON c.course_id = p.course_id
            WHERE p.status = 'ACTIVE'
              AND c.approval_status = 'APPROVED'
              AND c.is_active = TRUE
              AND c.deleted_at IS NULL
              AND p.start_date <= CURRENT_DATE
              AND p.expiry_date >= CURRENT_DATE
              AND p.start_date >= CURRENT_DATE - 1
              AND NOT EXISTS (SELECT 1 FROM notification_broadcasts nb
                              WHERE nb.source_type = 'PROMOTION' AND nb.source_id = p.promotion_id)
            ORDER BY p.promotion_id
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final NotificationBroadcastRepository broadcasts;
    private final NotificationClock clock;
    private final boolean enabled;

    public AutoBroadcastScanner(NamedParameterJdbcTemplate jdbc,
                                NotificationBroadcastRepository broadcasts,
                                NotificationClock clock,
                                @Value("${edumarket.notifications.auto-enabled}") boolean enabled) {
        this.jdbc = jdbc;
        this.broadcasts = broadcasts;
        this.clock = clock;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${edumarket.notifications.auto-scan-ms}", initialDelay = 20_000)
    public void scan() {
        if (!enabled) return;
        try {
            scanNewCourses();
            scanNewPromotions();
        } catch (Exception e) {
            // A scan problem (e.g. table not migrated yet) must never crash the server.
            log.error("Auto-broadcast scan failed: {}", e.getMessage());
        }
    }

    private void scanNewCourses() {
        List<Map<String, Object>> courses = jdbc.queryForList(NEW_COURSES_SQL, Map.of());
        for (Map<String, Object> c : courses) {
            Long courseId = ((Number) c.get("course_id")).longValue();
            String title = String.valueOf(c.get("title"));
            String description = c.get("description") == null ? "" : String.valueOf(c.get("description")).trim();

            NotificationBroadcast b = new NotificationBroadcast();
            b.setType(NotificationBroadcast.NEW_COURSE);
            b.setTitle("New course: " + truncate(title, 180));
            b.setMessage("A new course just launched on EduMarket: " + title + "."
                    + (description.isEmpty() ? "" : " " + truncate(description, 300)));
            b.setCourseId(courseId);
            b.setSourceType("COURSE");
            b.setSourceId(courseId);
            queue(b);
        }
    }

    private void scanNewPromotions() {
        List<Map<String, Object>> promos = jdbc.queryForList(NEW_PROMOTIONS_SQL, Map.of());
        for (Map<String, Object> p : promos) {
            Long promotionId = ((Number) p.get("promotion_id")).longValue();
            Long courseId = ((Number) p.get("course_id")).longValue();
            String title = String.valueOf(p.get("title"));

            NotificationBroadcast b = new NotificationBroadcast();
            b.setType(NotificationBroadcast.DISCOUNT);
            b.setTitle("Discount on " + truncate(title, 170));
            b.setMessage("Save on " + title + "! Use coupon code " + p.get("coupon_code")
                    + " before " + p.get("expiry_date") + ".");
            b.setCourseId(courseId);
            b.setPromotionId(promotionId);
            b.setSourceType("PROMOTION");
            b.setSourceId(promotionId);
            queue(b);
        }
    }

    /** Saves the broadcast as SCHEDULED for "now"; the dispatcher picks it up on its next run. */
    private void queue(NotificationBroadcast b) {
        b.setSendEmail(true);
        b.setStatus(NotificationBroadcast.SCHEDULED);
        b.setScheduledAt(clock.now());
        b.setCreatedAt(clock.now());
        try {
            broadcasts.save(b);
            log.info("Auto-broadcast queued: {}", b.getTitle());
        } catch (DataIntegrityViolationException dup) {
            // Another server instance queued the same course/promotion first - that is fine.
            log.debug("Already announced: {} {}", b.getSourceType(), b.getSourceId());
        }
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
