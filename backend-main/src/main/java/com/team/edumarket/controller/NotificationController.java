package com.team.edumarket.controller;

import com.team.edumarket.dto.BroadcastRequest;
import com.team.edumarket.model.Notification;
import com.team.edumarket.model.NotificationBroadcast;
import com.team.edumarket.dto.SegmentRequest;
import com.team.edumarket.repository.NotificationRepository;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.AudienceService;
import com.team.edumarket.service.BroadcastService;
import com.team.edumarket.service.NotificationLookupService;
import com.team.edumarket.service.SegmentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Feature 14: Automated Notification & Update Broadcaster.
 *
 *  Admin side   : /broadcasts, /segments, /options, /audience-preview
 *  Student side : /students (picker), /inbox/{userId}...
 */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final BroadcastService broadcasts;
    private final AudienceService audience;
    private final SegmentService segments;
    private final NotificationLookupService lookup;
    private final NotificationRepository notifications;

    public NotificationController(BroadcastService broadcasts,
                                  AudienceService audience,
                                  SegmentService segments,
                                  NotificationLookupService lookup,
                                  NotificationRepository notifications) {
        this.broadcasts = broadcasts;
        this.audience = audience;
        this.segments = segments;
        this.lookup = lookup;
        this.notifications = notifications;
    }

    // ------------------------------------------------------------ admin: broadcasts

    @GetMapping("/options")
    public Map<String, Object> options() {
        return lookup.options();
    }

    @GetMapping("/broadcasts")
    public List<NotificationBroadcast> listBroadcasts() {
        return broadcasts.list();
    }

    @GetMapping("/broadcasts/{id}")
    public NotificationBroadcast getBroadcast(@PathVariable Long id) {
        return broadcasts.get(id);
    }

    @PostMapping("/broadcasts")
    public ResponseEntity<NotificationBroadcast> createBroadcast(@RequestBody BroadcastRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(broadcasts.create(request));
    }

    @PostMapping("/broadcasts/{id}/send-now")
    public NotificationBroadcast sendNow(@PathVariable Long id) {
        return broadcasts.sendNow(id);
    }

    @PostMapping("/broadcasts/{id}/cancel")
    public NotificationBroadcast cancel(@PathVariable Long id) {
        return broadcasts.cancel(id);
    }

    /** "Who would get this?" - same rules as a real send, but nothing is saved or sent. */
    @PostMapping("/audience-preview")
    public Map<String, Object> previewAudience(@RequestBody BroadcastRequest request) {
        List<AudienceService.Recipient> people = audience.resolve(broadcasts.build(request));
        List<Map<String, String>> sample = people.stream()
                .limit(8)
                .map(p -> Map.of("name", String.valueOf(p.name()), "email", String.valueOf(p.email())))
                .toList();
        return Map.of("count", people.size(), "sample", sample);
    }

    // ------------------------------------------------------------ admin: segments

    @GetMapping("/segments")
    public List<Map<String, Object>> listSegments() {
        return segments.list();
    }

    @PostMapping("/segments")
    public ResponseEntity<Map<String, Object>> createSegment(@RequestBody SegmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(segments.create(request));
    }

    // ------------------------------------------------------------ student inbox

    @GetMapping("/students")
    public List<Map<String, Object>> students() {
        return lookup.students();
    }

    @GetMapping("/inbox/{userId}")
    public List<Notification> inbox(@PathVariable Long userId, Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        SecurityUtils.requireSelfOrAdmin(claims, userId);
        return notifications.findTop50ByUserIdOrderByCreatedAtDesc(userId);
    }

    @GetMapping("/inbox/{userId}/unread-count")
    public Map<String, Long> unreadCount(@PathVariable Long userId, Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        SecurityUtils.requireSelfOrAdmin(claims, userId);
        return Map.of("count", notifications.countByUserIdAndReadFlagFalse(userId));
    }

    @PutMapping("/inbox/{userId}/read-all")
    public Map<String, Integer> markAllRead(@PathVariable Long userId, Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        SecurityUtils.requireSelfOrAdmin(claims, userId);
        return Map.of("updated", notifications.markAllRead(userId));
    }

    @PutMapping("/inbox/{userId}/{notificationId}/read")
    public Map<String, Integer> markRead(
            @PathVariable Long userId,
            @PathVariable Long notificationId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        SecurityUtils.requireSelfOrAdmin(claims, userId);
        int updated = notifications.markRead(notificationId, userId);
        if (updated == 0 && !notifications.existsById(notificationId)) {
            throw new NoSuchElementException("Notification " + notificationId + " not found.");
        }
        return Map.of("updated", updated);
    }

    // ------------------------------------------------------------ errors (only for this controller)

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }
}
