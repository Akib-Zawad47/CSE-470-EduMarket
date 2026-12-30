package com.team.edumarket.service;

import com.team.edumarket.model.NotificationBroadcast;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Works out WHICH students receive a broadcast ("segmented students ... in their selected fields").
 *
 * A student's fields of interest come from data the platform already has:
 *   - their major,
 *   - the courses they enrolled in,
 *   - the courses they viewed / searched / added to cart (funnel_events).
 *
 * Audience priority: saved segment > interest keyword > students related to the course > everyone.
 */
@Service
public class AudienceService {

    /** One person who will receive a broadcast. */
    public record Recipient(Long userId, String name, String email) {
    }

    /**
     * SQL condition (alias "s" = students) that is true when the student is interested in the
     * keyword bound as :pat (an ILIKE pattern). Shared with SegmentService.
     */
    public static final String INTEREST_MATCH = """
            (s.major ILIKE :pat
             OR EXISTS (SELECT 1 FROM enrollments e JOIN courses c ON c.course_id = e.course_id
                        WHERE e.student_id = s.user_id
                          AND (c.title ILIKE :pat OR c.description ILIKE :pat))
             OR EXISTS (SELECT 1 FROM funnel_events f JOIN courses c ON c.course_id = f.course_id
                        WHERE f.user_id = s.user_id
                          AND (c.title ILIKE :pat OR c.description ILIKE :pat)))
            """;

    private static final String ALL_STUDENTS_SQL = """
            SELECT u.user_id, u.name, u.email
            FROM students s JOIN users u ON u.user_id = s.user_id
            ORDER BY u.user_id
            """;

    private static final String SEGMENT_SQL = """
            SELECT u.user_id, u.name, u.email
            FROM segment_members sm JOIN users u ON u.user_id = sm.student_id
            WHERE sm.segment_id = :sid
            ORDER BY u.user_id
            """;

    private static final String INTEREST_SQL = """
            SELECT DISTINCT u.user_id, u.name, u.email
            FROM students s JOIN users u ON u.user_id = s.user_id
            WHERE\s""" + INTEREST_MATCH + """
            ORDER BY u.user_id
            """;

    /**
     * Students related to one specific course: a word of their major appears in the course text,
     * or they enrolled in / viewed another course by the same instructor.
     */
    private static final String RELATED_TO_COURSE_SQL = """
            SELECT DISTINCT u.user_id, u.name, u.email
            FROM students s
            JOIN users u ON u.user_id = s.user_id
            CROSS JOIN courses c
            WHERE c.course_id = :cid
              AND (
                EXISTS (SELECT 1 FROM regexp_split_to_table(lower(COALESCE(s.major, '')), '[^[:alnum:]]+') AS w
                        WHERE length(w) >= 3
                          AND w NOT IN ('and', 'the', 'for', 'with', 'from')
                          AND (c.title ILIKE '%' || w || '%' OR c.description ILIKE '%' || w || '%'))
                OR EXISTS (SELECT 1 FROM enrollments e JOIN courses c2 ON c2.course_id = e.course_id
                           WHERE e.student_id = s.user_id AND c2.instructor_id = c.instructor_id)
                OR EXISTS (SELECT 1 FROM funnel_events f JOIN courses c2 ON c2.course_id = f.course_id
                           WHERE f.user_id = s.user_id AND c2.instructor_id = c.instructor_id
                             AND c2.course_id <> c.course_id)
              )
            ORDER BY u.user_id
            """;

    private static final String ENROLLED_IN_COURSE_SQL = """
            SELECT e.student_id FROM enrollments e
            WHERE e.course_id = :cid AND e.status <> 'CANCELLED'
            """;

    private static final RowMapper<Recipient> RECIPIENT_MAPPER = (rs, i) ->
            new Recipient(rs.getLong("user_id"), rs.getString("name"), rs.getString("email"));

    private final NamedParameterJdbcTemplate jdbc;

    public AudienceService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Resolves the final list of recipients for a broadcast. */
    public List<Recipient> resolve(NotificationBroadcast b) {
        List<Recipient> found;

        if (b.getSegmentId() != null) {
            found = jdbc.query(SEGMENT_SQL, Map.of("sid", b.getSegmentId()), RECIPIENT_MAPPER);
        } else if (hasText(b.getInterestField())) {
            found = jdbc.query(INTEREST_SQL, Map.of("pat", likePattern(b.getInterestField())), RECIPIENT_MAPPER);
        } else if (b.getCourseId() != null) {
            found = jdbc.query(RELATED_TO_COURSE_SQL, Map.of("cid", b.getCourseId()), RECIPIENT_MAPPER);
        } else {
            found = jdbc.query(ALL_STUDENTS_SQL, Map.of(), RECIPIENT_MAPPER);
        }

        // Do not tell someone about a "new course" / "discount" for a course they already own.
        boolean courseSpecific = NotificationBroadcast.NEW_COURSE.equals(b.getType())
                || NotificationBroadcast.DISCOUNT.equals(b.getType());
        if (courseSpecific && b.getCourseId() != null) {
            Set<Long> enrolled = new HashSet<>(jdbc.queryForList(
                    ENROLLED_IN_COURSE_SQL, Map.of("cid", b.getCourseId()), Long.class));
            found = found.stream().filter(r -> !enrolled.contains(r.userId())).collect(Collectors.toList());
        }
        return found;
    }

    /** Turns a keyword into a safe ILIKE pattern: "100%" is searched literally, not as a wildcard. */
    public static String likePattern(String keyword) {
        String k = keyword.trim()
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + k + "%";
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
