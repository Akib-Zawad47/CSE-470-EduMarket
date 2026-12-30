package com.team.edumarket.service;

import com.team.edumarket.model.Course;
import com.team.edumarket.model.Enrollment;
import com.team.edumarket.model.Recommendation;
import com.team.edumarket.repository.CourseRepository;
import com.team.edumarket.repository.EnrollmentRepository;
import com.team.edumarket.repository.RecommendationRepository;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Generates personalized course recommendations strictly over approved, active, non-deleted courses.
 * Combines stored recommendations with live interest-category, student-major, and enrollment-affinity
 * scoring while excluding courses the student is already enrolled in.
 */
@Service
public class RecommendationService {

    private final RecommendationRepository recommendationRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final JdbcTemplate jdbcTemplate;

    @Autowired
    public RecommendationService(
            RecommendationRepository recommendationRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            JdbcTemplate jdbcTemplate
    ) {
        this.recommendationRepository = recommendationRepository;
        this.courseRepository = courseRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public RecommendationService(RecommendationRepository recommendationRepository) {
        this(recommendationRepository, null, null, null);
    }

    /** Returns recommendations pointing exclusively to approved, active, non-deleted courses. */
    public List<Recommendation> getRecommendationsForStudent(Long studentId) {
        Set<Long> enrolledCourseIds = loadEnrolledCourseIds(studentId);
        List<Recommendation> stored = recommendationRepository.findByStudentIdOrderByScoreDesc(studentId).stream()
                .filter(rec -> rec.getCourse() != null
                        && rec.getCourse().isPubliclyVisible()
                        && !enrolledCourseIds.contains(rec.getCourse().getCourseId()))
                .collect(Collectors.toCollection(ArrayList::new));

        if (courseRepository == null) {
            return stored;
        }

        Set<Long> alreadyIncluded = stored.stream()
                .map(r -> r.getCourse().getCourseId())
                .collect(Collectors.toSet());

        List<Course> candidateCourses = courseRepository.findAll().stream()
                .filter(Course::isPubliclyVisible)
                .filter(c -> !enrolledCourseIds.contains(c.getCourseId()))
                .filter(c -> !alreadyIncluded.contains(c.getCourseId()))
                .toList();

        if (candidateCourses.isEmpty()) {
            return stored;
        }

        Set<String> interestTokens = loadStudentInterestTokens(studentId);
        Set<Long> enrolledInstructorIds = loadEnrolledInstructorIds(enrolledCourseIds);

        List<Recommendation> dynamic = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (Course course : candidateCourses) {
            float score = computeCourseRelevance(course, interestTokens, enrolledInstructorIds);
            Recommendation rec = new Recommendation();
            rec.setStudentId(studentId);
            rec.setCourse(course);
            rec.setScore(score);
            rec.setGeneratedAt(now);
            dynamic.add(rec);
        }

        dynamic.sort(Comparator.comparing(Recommendation::getScore, Comparator.nullsLast(Comparator.reverseOrder())));

        List<Recommendation> merged = new ArrayList<>(stored);
        int needed = Math.max(0, 6 - merged.size());
        for (int i = 0; i < Math.min(needed, dynamic.size()); i++) {
            merged.add(dynamic.get(i));
        }
        return merged;
    }

    private float computeCourseRelevance(Course course, Set<String> interestTokens, Set<Long> enrolledInstructorIds) {
        float score = 0.50f;
        String haystack = ((course.getTitle() != null ? course.getTitle() : "") + " "
                + (course.getDescription() != null ? course.getDescription() : "") + " "
                + (course.getLevel() != null ? course.getLevel() : "")).toLowerCase(Locale.ROOT);

        int matches = 0;
        for (String token : interestTokens) {
            if (token.length() >= 3 && haystack.contains(token)) {
                matches++;
            }
        }
        score += Math.min(0.35f, matches * 0.12f);

        if (course.getInstructorId() != null && enrolledInstructorIds.contains(course.getInstructorId())) {
            score += 0.10f;
        }
        return Math.min(0.99f, Math.round(score * 100.0f) / 100.0f);
    }

    private Set<Long> loadEnrolledCourseIds(Long studentId) {
        if (enrollmentRepository == null || studentId == null) {
            return Set.of();
        }
        return enrollmentRepository.findByStudentId(studentId).stream()
                .filter(e -> Enrollment.STATUS_ACTIVE.equalsIgnoreCase(e.getStatus())
                        || Enrollment.STATUS_COMPLETED.equalsIgnoreCase(e.getStatus()))
                .map(Enrollment::getCourseId)
                .collect(Collectors.toSet());
    }

    private Set<Long> loadEnrolledInstructorIds(Set<Long> enrolledCourseIds) {
        if (courseRepository == null || enrolledCourseIds.isEmpty()) {
            return Set.of();
        }
        return courseRepository.findAllById(enrolledCourseIds).stream()
                .map(Course::getInstructorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private Set<String> loadStudentInterestTokens(Long studentId) {
        Set<String> tokens = new LinkedHashSet<>();
        if (jdbcTemplate == null || studentId == null) {
            return tokens;
        }
        try {
            List<String> interests = jdbcTemplate.queryForList(
                    """
                    SELECT ic.interest_name
                    FROM student_interests si
                    JOIN interest_categories ic ON ic.interest_id = si.interest_id
                    WHERE si.student_id = ?
                    """,
                    String.class,
                    studentId
            );
            for (String interest : interests) {
                addTokens(tokens, interest);
            }
        } catch (Exception ignored) {
            // Optional table in isolated tests
        }
        try {
            List<String> majors = jdbcTemplate.queryForList(
                    "SELECT major FROM students WHERE user_id = ? AND major IS NOT NULL",
                    String.class,
                    studentId
            );
            for (String major : majors) {
                addTokens(tokens, major);
            }
        } catch (Exception ignored) {
            // Optional in isolated tests
        }
        return tokens;
    }

    private void addTokens(Set<String> out, String text) {
        if (text == null || text.isBlank()) return;
        for (String part : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (part.length() >= 3) {
                out.add(part);
            }
        }
    }
}
