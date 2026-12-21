package com.edumarket.core.services;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Small read-only lists the Broadcaster screen needs for its drop-downs. */
@Service
public class NotificationLookupService {

    private static final String STUDENTS_SQL = """
            SELECT u.user_id AS "userId", u.name AS "name", u.email AS "email", s.major AS "major",
                   (SELECT COUNT(*) FROM notifications n
                     WHERE n.user_id = u.user_id AND n.is_read = FALSE) AS "unreadCount"
            FROM students s JOIN users u ON u.user_id = s.user_id
            ORDER BY u.name
            """;

    private static final String COURSES_SQL =
            "SELECT course_id AS \"courseId\", title AS \"title\" FROM courses ORDER BY course_id";

    private static final String PROMOTIONS_SQL = """
            SELECT p.promotion_id AS "promotionId", p.coupon_code AS "couponCode",
                   p.course_id AS "courseId", p.status AS "status"
            FROM promotions p ORDER BY p.promotion_id DESC
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final SegmentService segments;
    private final EmailService email;

    public NotificationLookupService(NamedParameterJdbcTemplate jdbc, SegmentService segments, EmailService email) {
        this.jdbc = jdbc;
        this.segments = segments;
        this.email = email;
    }

    public List<Map<String, Object>> students() {
        return jdbc.queryForList(STUDENTS_SQL, Map.of());
    }

    /** Everything the compose form needs in one call. */
    public Map<String, Object> options() {
        Map<String, Object> out = new HashMap<>();
        out.put("courses", jdbc.queryForList(COURSES_SQL, Map.of()));
        out.put("promotions", jdbc.queryForList(PROMOTIONS_SQL, Map.of()));
        out.put("segments", segments.list());
        out.put("emailEnabled", email.isEnabled());
        return out;
    }
}
