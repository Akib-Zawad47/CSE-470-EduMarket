package com.team.edumarket.controller;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:3000"})
public class StudentWishlistController {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public StudentWishlistController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    public record AuthRequest(String email, String password, String name, String major, String level) {}

    public record StudentDto(long studentId, String name, String email, String major, String level, int rewardPoints, String role) {}

    public record CourseItemDto(
            long courseId,
            String title,
            String description,
            String level,
            double price,
            String instructorName,
            double avgRating
    ) {}

    @PostMapping("/student-portal/login")
    public StudentDto login(@RequestBody AuthRequest req) {
        String email = req.email() == null ? "" : req.email().trim();
        String pass = req.password() == null ? "" : req.password().trim();
        String sql = """
                SELECT u.user_id, u.name, u.email, u.role, u.password_hash, COALESCE(s.major, 'CSE') AS major,
                       COALESCE(s.level, 'Undergraduate') AS level, COALESCE(s.reward_points, 0) AS reward_points
                FROM users u
                LEFT JOIN students s ON s.user_id = u.user_id
                WHERE LOWER(u.email) = LOWER(?)
                """;
        record AuthRow(StudentDto dto, String passwordHash) {}
        List<AuthRow> rows = jdbc.query(sql, (rs, n) -> new AuthRow(
                new StudentDto(
                        rs.getLong("user_id"),
                        rs.getString("name"),
                        rs.getString("email"),
                        rs.getString("major"),
                        rs.getString("level"),
                        rs.getInt("reward_points"),
                        rs.getString("role")
                ),
                rs.getString("password_hash")
        ), email);

        if (rows.isEmpty() || !matchesPassword(pass, rows.get(0).passwordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Email ID or Password");
        }
        return rows.get(0).dto();
    }

    private boolean matchesPassword(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null || storedHash.isBlank()) {
            return false;
        }
        if (storedHash.startsWith("$2a$") || storedHash.startsWith("$2b$") || storedHash.startsWith("$2y$")) {
            return passwordEncoder.matches(rawPassword, storedHash);
        }
        return rawPassword.equals(storedHash);
    }

    @PostMapping("/student-portal/register")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentDto register(@RequestBody AuthRequest req) {
        String email = req.email() == null ? "" : req.email().trim();
        String pass = req.password() == null ? "" : req.password().trim();
        String name = (req.name() == null || req.name().isBlank()) ? "Student " + email : req.name().trim();
        String major = (req.major() == null || req.major().isBlank()) ? "CSE" : req.major().trim();
        String level = (req.level() == null || req.level().isBlank()) ? "Undergraduate" : req.level().trim();

        if (email.isEmpty() || pass.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email ID and password are required");
        }

        String encodedPass = passwordEncoder.encode(pass);

        Long userId = jdbc.queryForObject("""
                INSERT INTO users (name, email, password_hash, role)
                VALUES (?, ?, ?, 'STUDENT')
                ON CONFLICT (email) DO UPDATE SET password_hash = EXCLUDED.password_hash, name = EXCLUDED.name
                RETURNING user_id
                """, Long.class, name, email, encodedPass);

        jdbc.update("""
                INSERT INTO students (user_id, major, level, reward_points)
                VALUES (?, ?, ?, 50)
                ON CONFLICT (user_id) DO NOTHING
                """, userId, major, level);

        return new StudentDto(userId, name, email, major, level, 50, "STUDENT");
    }

    @GetMapping("/student-portal/courses")
    public List<CourseItemDto> listAllCourses() {
        String sql = """
                SELECT c.course_id, c.title, c.description, c.level, c.price,
                       u.name AS instructor_name,
                       COALESCE((SELECT ROUND(AVG(rv.rating)::numeric, 2) FROM reviews rv WHERE rv.course_id = c.course_id), 4.8) AS avg_rating
                FROM courses c
                JOIN users u ON u.user_id = c.instructor_id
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
    public List<CourseItemDto> getWishlist(@PathVariable("studentId") long studentId) {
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
        ), studentId);
    }

    @PostMapping("/wishlist/{studentId}/{courseId}")
    public Map<String, Object> addToWishlist(
            @PathVariable("studentId") long studentId,
            @PathVariable("courseId") long courseId) {
        jdbc.update("""
                INSERT INTO wishlists (student_id, course_id)
                VALUES (?, ?)
                ON CONFLICT (student_id, course_id) DO NOTHING
                """, studentId, courseId);
        return Map.of("status", "added", "studentId", studentId, "courseId", courseId);
    }

    @DeleteMapping("/wishlist/{studentId}/{courseId}")
    public Map<String, Object> removeFromWishlist(
            @PathVariable("studentId") long studentId,
            @PathVariable("courseId") long courseId) {
        jdbc.update("DELETE FROM wishlists WHERE student_id = ? AND course_id = ?", studentId, courseId);
        return Map.of("status", "removed", "studentId", studentId, "courseId", courseId);
    }
}
