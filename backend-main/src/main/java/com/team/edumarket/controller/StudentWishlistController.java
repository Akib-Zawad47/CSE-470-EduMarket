package com.team.edumarket.controller;

import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.LeadScoringService;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Student catalog listing and wishlist management.
 * Legacy /api/student-portal/login and /api/student-portal/register endpoints were removed in Phase 1
 * to eliminate unauthenticated account takeover and plaintext password fallback.
 */
@RestController
@RequestMapping("/api")
public class StudentWishlistController {

    private final JdbcTemplate jdbc;
    private final LeadScoringService leadScoringService;

    @Autowired
    public StudentWishlistController(
            JdbcTemplate jdbc,
            @Autowired(required = false) LeadScoringService leadScoringService
    ) {
        this.jdbc = jdbc;
        this.leadScoringService = leadScoringService;
    }

    public StudentWishlistController(JdbcTemplate jdbc) {
        this(jdbc, null);
    }

    public record CourseItemDto(
            long courseId,
            String title,
            String description,
            String level,
            double price,
            String instructorName,
            double avgRating
    ) {}

    @GetMapping("/student-portal/courses")
    public List<CourseItemDto> listAllCourses() {
        String sql = """
                SELECT c.course_id, c.title, c.description, c.level, c.price,
                       u.name AS instructor_name,
                       COALESCE((SELECT ROUND(AVG(rv.rating)::numeric, 2) FROM reviews rv WHERE rv.course_id = c.course_id), 4.8) AS avg_rating
                FROM courses c
                JOIN users u ON u.user_id = c.instructor_id
                WHERE c.approval_status = 'APPROVED'
                  AND c.is_active = TRUE
                  AND c.deleted_at IS NULL
                ORDER BY c.course_id ASC
                """;
        return jdbc.query(sql, (rs, n) -> new CourseItemDto(
                rs.getLong("course_id"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("level"),
                rs.getDouble("price"),
                rs.getString("instructor_name"),
                rs.getDouble("avg_rating")
        ));
    }

    @GetMapping("/wishlist/{studentId}")
    public List<CourseItemDto> getWishlist(@PathVariable("studentId") long studentId, Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        SecurityUtils.requireSelf(claims, studentId);

        String sql = """
                SELECT c.course_id, c.title, c.description, c.level, c.price,
                       u.name AS instructor_name,
                       COALESCE((SELECT ROUND(AVG(rv.rating)::numeric, 2) FROM reviews rv WHERE rv.course_id = c.course_id), 4.8) AS avg_rating
                FROM wishlists w
                JOIN courses c ON c.course_id = w.course_id
                JOIN users u ON u.user_id = c.instructor_id
                WHERE w.student_id = ?
                ORDER BY w.added_at DESC
                """;
        return jdbc.query(sql, (rs, n) -> new CourseItemDto(
                rs.getLong("course_id"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("level"),
                rs.getDouble("price"),
                rs.getString("instructor_name"),
                rs.getDouble("avg_rating")
        ), claims.userId());
    }

    @PostMapping("/wishlist/{studentId}/{courseId}")
    public Map<String, Object> addToWishlist(
            @PathVariable("studentId") long studentId,
            @PathVariable("courseId") long courseId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        SecurityUtils.requireSelf(claims, studentId);

        Integer published = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM courses
                WHERE course_id = ?
                  AND approval_status = 'APPROVED'
                  AND is_active = TRUE
                  AND deleted_at IS NULL
                """, Integer.class, courseId);
        if (published == null || published == 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Course is not approved or available to add to wishlist."
            );
        }

        int inserted = jdbc.update("""
                INSERT INTO wishlists (student_id, course_id)
                VALUES (?, ?)
                ON CONFLICT (student_id, course_id) DO NOTHING
                """, claims.userId(), courseId);
        if (inserted > 0 && leadScoringService != null) {
            try {
                leadScoringService.recordAutomaticStudentEvent(claims.userId(), courseId, "PAGE_VIEW");
            } catch (Exception ignored) {
                // Automatic lead signal tracking must never block wishlist bookmarking
            }
        }
        return Map.of("status", "added", "studentId", claims.userId(), "courseId", courseId);
    }

    @DeleteMapping("/wishlist/{studentId}/{courseId}")
    public Map<String, Object> removeFromWishlist(
            @PathVariable("studentId") long studentId,
            @PathVariable("courseId") long courseId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        SecurityUtils.requireSelf(claims, studentId);

        jdbc.update("DELETE FROM wishlists WHERE student_id = ? AND course_id = ?", claims.userId(), courseId);
        return Map.of("status", "removed", "studentId", claims.userId(), "courseId", courseId);
    }
}
