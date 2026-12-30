package com.team.edumarket.repository;

import com.team.edumarket.model.Lead;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeadRepository extends JpaRepository<Lead, Long> {

    @Query("""
            SELECT l FROM Lead l
            LEFT JOIN FETCH l.landingPage
            ORDER BY l.score DESC, l.createdAt DESC
            """)
    List<Lead> findAllPrioritized();

    @Query("""
            SELECT l FROM Lead l
            LEFT JOIN FETCH l.landingPage
            WHERE l.stage = :stage
            ORDER BY l.score DESC, l.createdAt DESC
            """)
    List<Lead> findByStagePrioritized(@Param("stage") String stage);

    @Query(value = """
            SELECT u.user_id
            FROM users u
            WHERE LOWER(u.email) = LOWER(:email)
            LIMIT 1
            """, nativeQuery = true)
    Optional<Long> findUserIdByEmail(@Param("email") String email);

    @Query(value = """
            SELECT fe.event_type, fe.course_id, fe.event_time
            FROM funnel_events fe
            JOIN users u ON fe.user_id = u.user_id
            WHERE LOWER(u.email) = LOWER(:email)
            ORDER BY fe.event_time DESC
            """, nativeQuery = true)
    List<Object[]> findEngagementSignalsByEmail(@Param("email") String email);

    Optional<Lead> findFirstByEmailIgnoreCase(String email);

    @Query(value = """
            SELECT u.name, u.email, u.phone
            FROM users u
            WHERE u.user_id = :userId
              AND UPPER(u.role) = 'STUDENT'
            LIMIT 1
            """, nativeQuery = true)
    List<Object[]> findStudentBasicById(@Param("userId") Long userId);

    @Query(value = """
            SELECT course_id
            FROM courses
            WHERE instructor_id = :instructorId
              AND approval_status = 'APPROVED'
              AND is_active = TRUE
              AND deleted_at IS NULL
            ORDER BY course_id ASC
            LIMIT 1
            """, nativeQuery = true)
    Optional<Long> findApprovedCourseIdByInstructorId(@Param("instructorId") Long instructorId);

    @Query(value = """
            SELECT course_id
            FROM courses
            ORDER BY course_id ASC
            LIMIT 1
            """, nativeQuery = true)
    Optional<Long> findFallbackCourseId();

    @Modifying
    @Query(value = """
            INSERT INTO funnel_events (user_id, course_id, event_type, event_time)
            VALUES (:userId, :courseId, :eventType, :eventTime)
            """, nativeQuery = true)
    void insertFunnelEvent(
            @Param("userId") Long userId,
            @Param("courseId") Long courseId,
            @Param("eventType") String eventType,
            @Param("eventTime") Timestamp eventTime
    );
}
