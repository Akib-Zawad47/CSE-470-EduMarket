package com.edumarket.core.services;

import com.edumarket.core.models.SegmentRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Student segments (existing tables `segments` and `segment_members`).
 * A segment is a saved group of students interested in one or more fields, e.g. ["python", "data"].
 */
@Service
public class SegmentService {

    private static final String LIST_SQL = """
            SELECT sg.segment_id AS "segmentId",
                   sg.name       AS "name",
                   CAST(sg.criteria AS TEXT) AS "criteria",
                   COUNT(sm.student_id)      AS "memberCount"
            FROM segments sg
            LEFT JOIN segment_members sm ON sm.segment_id = sg.segment_id
            GROUP BY sg.segment_id
            ORDER BY sg.segment_id
            """;

    private static final String INSERT_SEGMENT_SQL = """
            INSERT INTO segments (admin_id, name, criteria)
            VALUES (:adminId, :name, CAST(:criteria AS jsonb))
            RETURNING segment_id
            """;

    private static final String ADD_MEMBERS_SQL = """
            INSERT INTO segment_members (segment_id, student_id)
            SELECT :sid, s.user_id FROM students s
            WHERE\s""" + AudienceService.INTEREST_MATCH + """
            ON CONFLICT DO NOTHING
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json;

    public SegmentService(NamedParameterJdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public List<Map<String, Object>> list() {
        return jdbc.queryForList(LIST_SQL, Map.of());
    }

    /** Creates a segment and fills it with every student matching at least one interest keyword. */
    @Transactional
    public Map<String, Object> create(SegmentRequest r) {
        if (r == null || r.name() == null || r.name().isBlank() || r.name().trim().length() > 120) {
            throw new IllegalArgumentException("name is required (max 120 characters).");
        }
        Set<String> interests = new LinkedHashSet<>();
        if (r.interests() != null) {
            for (String i : r.interests()) {
                if (i != null && !i.isBlank()) interests.add(i.trim());
            }
        }
        if (interests.isEmpty()) {
            throw new IllegalArgumentException("Add at least one interest keyword, e.g. \"python\".");
        }
        if (interests.size() > 10) {
            throw new IllegalArgumentException("A segment can have at most 10 interest keywords.");
        }

        Long adminId = resolveAdmin(r.adminId());

        String criteria;
        try {
            criteria = json.writeValueAsString(Map.of("interests", interests));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not build segment criteria.", e);
        }

        Long segmentId = jdbc.queryForObject(INSERT_SEGMENT_SQL,
                Map.of("adminId", adminId, "name", r.name().trim(), "criteria", criteria), Long.class);

        for (String interest : interests) {
            jdbc.update(ADD_MEMBERS_SQL, Map.of("sid", segmentId, "pat", AudienceService.likePattern(interest)));
        }

        return list().stream()
                .filter(row -> segmentId.equals(((Number) row.get("segmentId")).longValue()))
                .findFirst()
                .orElseThrow();
    }

    private Long resolveAdmin(Long requested) {
        if (requested != null) {
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM admins WHERE user_id = :id",
                    Map.of("id", requested), Integer.class);
            if (n == null || n == 0) {
                throw new IllegalArgumentException("adminId " + requested + " is not an admin.");
            }
            return requested;
        }
        List<Long> admins = jdbc.queryForList("SELECT user_id FROM admins ORDER BY user_id LIMIT 1", Map.of(), Long.class);
        if (admins.isEmpty()) {
            throw new IllegalStateException("No admin user exists yet; a segment needs an owner (admins table is empty).");
        }
        return admins.get(0);
    }
}
