package com.team.edumarket.service;

import com.team.edumarket.dto.CourseRevisionDto;
import com.team.edumarket.dto.CourseSummaryDto;
import com.team.edumarket.dto.CourseWriteRequest;
import com.team.edumarket.dto.InstructorCourseDto;
import com.team.edumarket.model.Course;
import com.team.edumarket.model.CourseReviewHistory;
import com.team.edumarket.model.CourseRevision;
import com.team.edumarket.model.Enrollment;
import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.CourseRepository;
import com.team.edumarket.repository.CourseReviewHistoryRepository;
import com.team.edumarket.repository.CourseRevisionRepository;
import com.team.edumarket.repository.EnrollmentRepository;
import com.team.edumarket.repository.RbacUserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CourseService {

    private final CourseRepository courseRepository;
    private final CourseRevisionRepository courseRevisionRepository;
    private final CourseReviewHistoryRepository courseReviewHistoryRepository;
    private final RbacUserRepository rbacUserRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final JdbcTemplate jdbcTemplate;

    @Autowired
    public CourseService(
            CourseRepository courseRepository,
            CourseRevisionRepository courseRevisionRepository,
            CourseReviewHistoryRepository courseReviewHistoryRepository,
            RbacUserRepository rbacUserRepository,
            EnrollmentRepository enrollmentRepository,
            JdbcTemplate jdbcTemplate
    ) {
        this.courseRepository = courseRepository;
        this.courseRevisionRepository = courseRevisionRepository;
        this.courseReviewHistoryRepository = courseReviewHistoryRepository;
        this.rbacUserRepository = rbacUserRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Public marketplace catalog: strictly APPROVED, active, non-deleted courses with enriched metadata. */
    @Transactional(readOnly = true)
    public List<CourseSummaryDto> listCourses() {
        List<Course> published = courseRepository.findAll().stream()
                .filter(Course::isPubliclyVisible)
                .sorted(Comparator.comparing(Course::getCourseId))
                .toList();

        Map<Long, String> instructorNames = rbacUserRepository.findAll().stream()
                .collect(Collectors.toMap(RbacUser::getUserId, RbacUser::getName, (a, b) -> a));
        Map<Long, RatingStats> ratingStats = loadRatingStats();
        Map<Long, Long> studentCounts = enrollmentRepository.findAll().stream()
                .filter(e -> Enrollment.STATUS_ACTIVE.equalsIgnoreCase(e.getStatus())
                        || Enrollment.STATUS_COMPLETED.equalsIgnoreCase(e.getStatus()))
                .collect(Collectors.groupingBy(Enrollment::getCourseId, Collectors.counting()));

        return published.stream()
                .map(c -> {
                    RatingStats rs = ratingStats.getOrDefault(c.getCourseId(), new RatingStats(0.0, 0L));
                    return new CourseSummaryDto(
                            c.getCourseId(),
                            c.getTitle(),
                            c.getDescription(),
                            c.getLevel(),
                            c.getPrice(),
                            c.getInstructorId(),
                            instructorNames.getOrDefault(c.getInstructorId(), "EduMarket Instructor"),
                            rs.avgRating(),
                            rs.reviewCount(),
                            studentCounts.getOrDefault(c.getCourseId(), 0L)
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InstructorCourseDto> listInstructorCourses(Long instructorId) {
        List<Course> owned = courseRepository.findByInstructorIdOrderByCreatedAtDesc(instructorId).stream()
                .filter(c -> c.getDeletedAt() == null)
                .toList();
        return toInstructorDtos(owned);
    }

    @Transactional
    public InstructorCourseDto createCourse(Long instructorId, CourseWriteRequest request) {
        ValidatedCourseInput input = validateInput(request);
        boolean submitNow = request.submitForReview() == null || Boolean.TRUE.equals(request.submitForReview());
        LocalDateTime now = LocalDateTime.now();

        Course course = new Course();
        course.setInstructorId(instructorId);
        course.setTitle(input.title());
        course.setDescription(input.description());
        course.setLevel(input.level());
        course.setPrice(input.price());
        course.setIsActive(Boolean.TRUE);
        course.setApprovalStatus(submitNow ? Course.APPROVAL_PENDING : Course.APPROVAL_DRAFT);
        course.setSubmittedAt(submitNow ? now : null);
        course.setPublishedAt(null);
        course.setCreatedAt(now);
        course.setUpdatedAt(now);

        Course saved = courseRepository.save(course);
        if (submitNow) {
            recordHistory(saved.getCourseId(), instructorId, "SUBMITTED", "New course submitted for administrator review.");
        }
        return toInstructorDto(saved);
    }

    /**
     * Updates an instructor-owned course.
     * - For DRAFT / PENDING / REJECTED courses: updates fields in place (resubmitting if requested).
     * - For APPROVED courses: stages substantive edits (title, description, level, price) in course_revisions
     *   with status PENDING_REVIEW without mutating the live published course row!
     */
    @Transactional
    public InstructorCourseDto updateCourse(Long courseId, Long instructorId, CourseWriteRequest request) {
        Course course = findOwnedCourseOrThrow(courseId, instructorId);
        ValidatedCourseInput input = validateInput(request);
        LocalDateTime now = LocalDateTime.now();

        if (Course.APPROVAL_APPROVED.equalsIgnoreCase(course.getApprovalStatus())) {
            if (!hasSubstantiveChange(course, input)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "No substantive changes detected to submit as a revision."
                );
            }

            // Supersede any older pending revision so only one active staged revision exists per course
            List<CourseRevision> existingPending =
                    courseRevisionRepository.findByCourseIdAndStatus(courseId, CourseRevision.STATUS_PENDING_REVIEW);
            for (CourseRevision old : existingPending) {
                old.setStatus(CourseRevision.STATUS_SUPERSEDED);
                courseRevisionRepository.save(old);
            }

            CourseRevision revision = new CourseRevision();
            revision.setCourseId(courseId);
            revision.setInstructorId(instructorId);
            revision.setProposedTitle(input.title());
            revision.setProposedDescription(input.description());
            revision.setProposedLevel(input.level());
            revision.setProposedPrice(input.price());
            revision.setChangeSummary(blankToNull(request.changeSummary()));
            revision.setStatus(CourseRevision.STATUS_PENDING_REVIEW);
            revision.setSubmittedAt(now);
            courseRevisionRepository.save(revision);

            // Keep live published fields untouched; only mark pendingRevisionStatus
            course.setPendingRevisionStatus(Course.REVISION_PENDING);
            course.setUpdatedAt(now);
            courseRepository.save(course);

            recordHistory(courseId, instructorId, "REVISION_SUBMITTED",
                    firstNonBlank(request.changeSummary(), "Staged revision submitted for administrator review."));
            return toInstructorDto(course);
        }

        // Non-approved course (DRAFT, PENDING, REJECTED): safe to edit directly
        course.setTitle(input.title());
        course.setDescription(input.description());
        course.setLevel(input.level());
        course.setPrice(input.price());
        course.setUpdatedAt(now);

        boolean submitNow = Boolean.TRUE.equals(request.submitForReview());
        if (submitNow && (Course.APPROVAL_DRAFT.equalsIgnoreCase(course.getApprovalStatus())
                || Course.APPROVAL_REJECTED.equalsIgnoreCase(course.getApprovalStatus()))) {
            String decision = Course.APPROVAL_REJECTED.equalsIgnoreCase(course.getApprovalStatus())
                    ? "RESUBMITTED"
                    : "SUBMITTED";
            course.setApprovalStatus(Course.APPROVAL_PENDING);
            course.setRejectionReason(null);
            course.setSubmittedAt(now);
            recordHistory(courseId, instructorId, decision,
                    firstNonBlank(request.changeSummary(), "Course submitted for administrator review."));
        }

        courseRepository.save(course);
        return toInstructorDto(course);
    }

    @Transactional
    public InstructorCourseDto submitCourse(Long courseId, Long instructorId, String notes) {
        Course course = findOwnedCourseOrThrow(courseId, instructorId);
        if (Course.APPROVAL_APPROVED.equalsIgnoreCase(course.getApprovalStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Course is already approved and published.");
        }
        if (Course.APPROVAL_PENDING.equalsIgnoreCase(course.getApprovalStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Course is already pending administrator review.");
        }

        String decision = Course.APPROVAL_REJECTED.equalsIgnoreCase(course.getApprovalStatus())
                ? "RESUBMITTED"
                : "SUBMITTED";
        LocalDateTime now = LocalDateTime.now();
        course.setApprovalStatus(Course.APPROVAL_PENDING);
        course.setRejectionReason(null);
        course.setSubmittedAt(now);
        course.setUpdatedAt(now);
        courseRepository.save(course);

        recordHistory(courseId, instructorId, decision,
                firstNonBlank(notes, "Course submitted for administrator approval."));
        return toInstructorDto(course);
    }

    /** Archives (deactivates) a course so it stops appearing in public catalog/checkout without breaking existing enrollments. */
    @Transactional
    public InstructorCourseDto archiveCourse(Long courseId, Long instructorId, String notes) {
        Course course = findOwnedCourseOrThrow(courseId, instructorId);
        course.setIsActive(Boolean.FALSE);
        course.setUpdatedAt(LocalDateTime.now());
        courseRepository.save(course);

        recordHistory(courseId, instructorId, "ARCHIVED",
                firstNonBlank(notes, "Course archived by instructor (existing enrollments preserved)."));
        return toInstructorDto(course);
    }

    @Transactional
    public InstructorCourseDto restoreCourse(Long courseId, Long instructorId, String notes) {
        Course course = findOwnedCourseOrThrow(courseId, instructorId);
        course.setIsActive(Boolean.TRUE);
        course.setUpdatedAt(LocalDateTime.now());
        courseRepository.save(course);

        recordHistory(courseId, instructorId, "RESTORED",
                firstNonBlank(notes, "Course restored to active status by instructor."));
        return toInstructorDto(course);
    }

    // ---- helpers ----

    private Course findOwnedCourseOrThrow(Long courseId, Long instructorId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found: " + courseId));
        if (course.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found: " + courseId);
        }
        if (!instructorId.equals(course.getInstructorId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage your own courses.");
        }
        return course;
    }

    private record ValidatedCourseInput(String title, String description, String level, BigDecimal price) {}

    private ValidatedCourseInput validateInput(CourseWriteRequest req) {
        if (req == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course payload is required.");
        }
        String title = req.title() == null ? "" : req.title().trim();
        if (title.length() < 3 || title.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course title must be between 3 and 200 characters.");
        }
        BigDecimal price = req.price();
        if (price == null || price.compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course price must be zero or positive.");
        }
        String description = req.description() == null ? "" : req.description().trim();
        String level = (req.level() == null || req.level().isBlank()) ? "Beginner" : req.level().trim();
        if (level.length() > 30) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course level must be at most 30 characters.");
        }
        return new ValidatedCourseInput(title, description, level, price.setScale(2, RoundingMode.HALF_UP));
    }

    private boolean hasSubstantiveChange(Course course, ValidatedCourseInput input) {
        boolean titleChanged = !Objects.equals(norm(course.getTitle()), norm(input.title()));
        boolean descChanged = !Objects.equals(norm(course.getDescription()), norm(input.description()));
        boolean levelChanged = !Objects.equals(norm(course.getLevel()), norm(input.level()));
        BigDecimal curPrice = course.getPrice() == null ? BigDecimal.ZERO : course.getPrice();
        boolean priceChanged = curPrice.compareTo(input.price()) != 0;
        return titleChanged || descChanged || levelChanged || priceChanged;
    }

    private void recordHistory(Long courseId, Long actorUserId, String decision, String notes) {
        CourseReviewHistory h = new CourseReviewHistory();
        h.setCourseId(courseId);
        h.setReviewerUserId(actorUserId);
        h.setDecision(decision);
        h.setNotes(notes);
        courseReviewHistoryRepository.save(h);
    }

    private InstructorCourseDto toInstructorDto(Course course) {
        return toInstructorDtos(List.of(course)).get(0);
    }

    private List<InstructorCourseDto> toInstructorDtos(List<Course> courses) {
        Map<Long, RbacUser> usersById = rbacUserRepository.findAll().stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, Long> enrollmentCounts = enrollmentRepository.findAll().stream()
                .collect(Collectors.groupingBy(Enrollment::getCourseId, Collectors.counting()));

        return courses.stream()
                .map(c -> {
                    List<CourseRevision> revs = courseRevisionRepository.findByCourseIdOrderBySubmittedAtDesc(c.getCourseId());
                    CourseRevision pending = revs.stream()
                            .filter(r -> CourseRevision.STATUS_PENDING_REVIEW.equalsIgnoreCase(r.getStatus()))
                            .findFirst()
                            .orElse(null);
                    CourseRevision latest = revs.isEmpty() ? null : revs.get(0);
                    return new InstructorCourseDto(
                            c.getCourseId(),
                            c.getInstructorId(),
                            c.getTitle(),
                            c.getDescription(),
                            c.getLevel(),
                            c.getPrice(),
                            c.getApprovalStatus(),
                            Boolean.TRUE.equals(c.getIsActive()),
                            c.getSubmittedAt(),
                            c.getPublishedAt(),
                            c.getApprovedAt(),
                            c.getRejectionReason(),
                            c.getPendingRevisionStatus(),
                            enrollmentCounts.getOrDefault(c.getCourseId(), 0L),
                            c.getCreatedAt(),
                            c.getUpdatedAt(),
                            pending != null ? toRevisionDto(c, pending, usersById) : null,
                            latest != null ? toRevisionDto(c, latest, usersById) : null
                    );
                })
                .toList();
    }

    public static CourseRevisionDto toRevisionDto(Course course, CourseRevision rev, Map<Long, RbacUser> usersById) {
        RbacUser inst = usersById.get(rev.getInstructorId());
        RbacUser reviewer = rev.getReviewedBy() != null ? usersById.get(rev.getReviewedBy()) : null;
        return new CourseRevisionDto(
                rev.getRevisionId(),
                rev.getCourseId(),
                rev.getInstructorId(),
                inst != null ? inst.getName() : "Instructor #" + rev.getInstructorId(),
                course != null ? course.getTitle() : null,
                course != null ? course.getDescription() : null,
                course != null ? course.getLevel() : null,
                course != null ? course.getPrice() : null,
                rev.getProposedTitle(),
                rev.getProposedDescription(),
                rev.getProposedLevel(),
                rev.getProposedPrice(),
                rev.getChangeSummary(),
                rev.getStatus(),
                rev.getSubmittedAt(),
                rev.getReviewedBy(),
                reviewer != null ? reviewer.getName() : null,
                rev.getReviewedAt(),
                rev.getReviewNotes()
        );
    }

    private record RatingStats(double avgRating, long reviewCount) {}

    private Map<Long, RatingStats> loadRatingStats() {
        Map<Long, RatingStats> map = new HashMap<>();
        if (jdbcTemplate == null) return map;
        try {
            jdbcTemplate.query(
                    "SELECT course_id, COALESCE(ROUND(AVG(rating)::numeric, 2), 0) AS avg_rating, COUNT(*) AS review_count FROM reviews GROUP BY course_id",
                    rs -> {
                        map.put(rs.getLong("course_id"),
                                new RatingStats(rs.getDouble("avg_rating"), rs.getLong("review_count")));
                    }
            );
        } catch (Exception ignored) {
            // Best-effort metadata when running isolated unit mocks
        }
        return map;
    }

    private String norm(String s) {
        return s == null ? "" : s.trim();
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private String firstNonBlank(String a, String b) {
        return (a != null && !a.isBlank()) ? a.trim() : b;
    }
}
