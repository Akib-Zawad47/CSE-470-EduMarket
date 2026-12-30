package com.team.edumarket.service;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.*;
import com.team.edumarket.repository.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Administrative governance, approval workflows, user/course lifecycle management,
 * platform monitoring, and audit trail service.
 */
@Service
public class AdminPortalService {

    private final RbacUserRepository rbacUserRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PaymentRepository paymentRepository;
    private final AffiliateRepository affiliateRepository;
    private final AdminAuditLogRepository auditLogRepository;
    private final CourseReviewHistoryRepository courseReviewHistoryRepository;
    private final CourseRevisionRepository courseRevisionRepository;
    private final JdbcTemplate jdbcTemplate;

    @org.springframework.beans.factory.annotation.Autowired
    public AdminPortalService(
            RbacUserRepository rbacUserRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            PaymentRepository paymentRepository,
            AffiliateRepository affiliateRepository,
            AdminAuditLogRepository auditLogRepository,
            CourseReviewHistoryRepository courseReviewHistoryRepository,
            CourseRevisionRepository courseRevisionRepository,
            JdbcTemplate jdbcTemplate
    ) {
        this.rbacUserRepository = rbacUserRepository;
        this.courseRepository = courseRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.paymentRepository = paymentRepository;
        this.affiliateRepository = affiliateRepository;
        this.auditLogRepository = auditLogRepository;
        this.courseReviewHistoryRepository = courseReviewHistoryRepository;
        this.courseRevisionRepository = courseRevisionRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public AdminPortalService(
            RbacUserRepository rbacUserRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            PaymentRepository paymentRepository,
            AffiliateRepository affiliateRepository,
            AdminAuditLogRepository auditLogRepository,
            CourseReviewHistoryRepository courseReviewHistoryRepository,
            JdbcTemplate jdbcTemplate
    ) {
        this(rbacUserRepository, courseRepository, enrollmentRepository, paymentRepository,
                affiliateRepository, auditLogRepository, courseReviewHistoryRepository, null, jdbcTemplate);
    }

    @Transactional(readOnly = true)
    public AdminDashboardDto getDashboardSummary() {
        List<RbacUser> allUsers = rbacUserRepository.findAllByOrderByCreatedAtDesc();
        List<RbacUser> nonDeletedUsers = allUsers.stream()
                .filter(u -> u.getDeletedAt() == null)
                .toList();

        long totalStudents = countByRole(nonDeletedUsers, "STUDENT");
        long totalInstructors = countByRole(nonDeletedUsers, "INSTRUCTOR");
        long totalAffiliates = countByRole(nonDeletedUsers, "AFFILIATE");
        long totalAdmins = countByRole(nonDeletedUsers, "ADMIN");

        long pendingStudents = nonDeletedUsers.stream()
                .filter(u -> "STUDENT".equalsIgnoreCase(u.getRole()) && "PENDING".equalsIgnoreCase(u.getApprovalStatus()))
                .count();
        long pendingInstructors = nonDeletedUsers.stream()
                .filter(u -> "INSTRUCTOR".equalsIgnoreCase(u.getRole()) && "PENDING".equalsIgnoreCase(u.getApprovalStatus()))
                .count();
        long pendingAffiliates = nonDeletedUsers.stream()
                .filter(u -> "AFFILIATE".equalsIgnoreCase(u.getRole()) && "PENDING".equalsIgnoreCase(u.getApprovalStatus()))
                .count();
        long pendingApplications = pendingStudents + pendingInstructors + pendingAffiliates;

        long approvedUsers = nonDeletedUsers.stream()
                .filter(u -> "APPROVED".equalsIgnoreCase(u.getApprovalStatus()))
                .count();
        long rejectedUsers = nonDeletedUsers.stream()
                .filter(u -> "REJECTED".equalsIgnoreCase(u.getApprovalStatus()))
                .count();

        long activeUsers = nonDeletedUsers.stream()
                .filter(u -> "ACTIVE".equalsIgnoreCase(u.getAccountStatus()))
                .count();
        long suspendedUsers = nonDeletedUsers.stream()
                .filter(u -> "SUSPENDED".equalsIgnoreCase(u.getAccountStatus()))
                .count();
        long deactivatedUsers = allUsers.stream()
                .filter(u -> u.getDeletedAt() != null || "DEACTIVATED".equalsIgnoreCase(u.getAccountStatus()))
                .count();

        List<Course> courses = courseRepository.findAll();
        long pendingCourses = courses.stream().filter(c -> Course.APPROVAL_PENDING.equalsIgnoreCase(c.getApprovalStatus())).count();
        long approvedCourses = courses.stream().filter(c -> Course.APPROVAL_APPROVED.equalsIgnoreCase(c.getApprovalStatus())).count();
        long rejectedCourses = courses.stream().filter(c -> Course.APPROVAL_REJECTED.equalsIgnoreCase(c.getApprovalStatus())).count();
        long pendingRevisions = courseRevisionRepository != null
                ? courseRevisionRepository.findByStatusOrderBySubmittedAtDesc(CourseRevision.STATUS_PENDING_REVIEW).size()
                : 0L;

        List<Enrollment> enrollments = enrollmentRepository.findAll();
        long activeEnrollments = enrollments.stream().filter(e -> Enrollment.STATUS_ACTIVE.equalsIgnoreCase(e.getStatus())).count();
        long completedEnrollments = enrollments.stream().filter(e -> Enrollment.STATUS_COMPLETED.equalsIgnoreCase(e.getStatus())).count();
        long pendingEnrollments = enrollments.stream().filter(e -> Enrollment.STATUS_PENDING.equalsIgnoreCase(e.getStatus())).count();
        long cancelledEnrollments = enrollments.stream().filter(e -> Enrollment.STATUS_CANCELLED.equalsIgnoreCase(e.getStatus())).count();

        List<Payment> payments = paymentRepository.findAll();
        long paidPayments = payments.stream().filter(p -> Payment.STATUS_PAID.equalsIgnoreCase(p.getPaymentStatus())).count();
        long failedPayments = payments.stream().filter(p -> Payment.STATUS_FAILED.equalsIgnoreCase(p.getPaymentStatus())).count();
        long pendingPayments = payments.stream().filter(p -> Payment.STATUS_PENDING.equalsIgnoreCase(p.getPaymentStatus())).count();
        long refundedPayments = payments.stream().filter(p -> Payment.STATUS_REFUNDED.equalsIgnoreCase(p.getPaymentStatus())).count();
        BigDecimal totalPaidRevenue = payments.stream()
                .filter(p -> Payment.STATUS_PAID.equalsIgnoreCase(p.getPaymentStatus()) && p.getAmount() != null)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        List<AdminAuditLogDto> recentActivity = listAuditLogs(null, null, 15);

        return new AdminDashboardDto(
                nonDeletedUsers.size(),
                totalStudents,
                totalInstructors,
                totalAffiliates,
                totalAdmins,
                pendingApplications,
                pendingStudents,
                pendingInstructors,
                pendingAffiliates,
                approvedUsers,
                rejectedUsers,
                activeUsers,
                suspendedUsers,
                deactivatedUsers,
                courses.size(),
                pendingCourses,
                approvedCourses,
                rejectedCourses,
                pendingRevisions,
                enrollments.size(),
                activeEnrollments,
                completedEnrollments,
                pendingEnrollments,
                cancelledEnrollments,
                payments.size(),
                paidPayments,
                failedPayments,
                pendingPayments,
                refundedPayments,
                totalPaidRevenue,
                recentActivity
        );
    }

    @Transactional(readOnly = true)
    public List<AdminUserDto> listUsers(
            String role,
            String approvalStatus,
            String accountStatus,
            String search,
            boolean includeDeleted
    ) {
        List<RbacUser> allUsers = rbacUserRepository.findAllByOrderByCreatedAtDesc();
        Map<Long, RbacUser> usersById = allUsers.stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));

        Map<Long, StudentSubtype> studentsById = loadStudentSubtypes();
        Map<Long, InstructorSubtype> instructorsById = loadInstructorSubtypes();
        Map<Long, Affiliate> affiliatesById = affiliateRepository.findAll().stream()
                .collect(Collectors.toMap(Affiliate::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, Long> enrollmentCounts = enrollmentRepository.findAll().stream()
                .collect(Collectors.groupingBy(Enrollment::getStudentId, Collectors.counting()));
        Map<Long, Long> courseCounts = courseRepository.findAll().stream()
                .filter(c -> c.getInstructorId() != null)
                .collect(Collectors.groupingBy(Course::getInstructorId, Collectors.counting()));

        String roleFilter = normalizeFilter(role);
        String approvalFilter = normalizeFilter(approvalStatus);
        String accountFilter = normalizeFilter(accountStatus);
        String searchLower = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        return allUsers.stream()
                .filter(u -> includeDeleted || u.getDeletedAt() == null)
                .filter(u -> roleFilter == null || roleFilter.equalsIgnoreCase(u.getRole()))
                .filter(u -> approvalFilter == null || approvalFilter.equalsIgnoreCase(u.getApprovalStatus()))
                .filter(u -> accountFilter == null || accountFilter.equalsIgnoreCase(u.getAccountStatus()))
                .filter(u -> searchLower.isEmpty()
                        || (u.getName() != null && u.getName().toLowerCase(Locale.ROOT).contains(searchLower))
                        || (u.getEmail() != null && u.getEmail().toLowerCase(Locale.ROOT).contains(searchLower))
                        || String.valueOf(u.getUserId()).equals(searchLower))
                .map(u -> toAdminUserDto(u, usersById, studentsById, instructorsById, affiliatesById, enrollmentCounts, courseCounts))
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminUserDto getUserDetail(Long userId) {
        RbacUser target = findUserOrThrow(userId);
        List<RbacUser> allUsers = rbacUserRepository.findAll();
        Map<Long, RbacUser> usersById = allUsers.stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, StudentSubtype> studentsById = loadStudentSubtypes();
        Map<Long, InstructorSubtype> instructorsById = loadInstructorSubtypes();
        Map<Long, Affiliate> affiliatesById = affiliateRepository.findAll().stream()
                .collect(Collectors.toMap(Affiliate::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, Long> enrollmentCounts = enrollmentRepository.findAll().stream()
                .collect(Collectors.groupingBy(Enrollment::getStudentId, Collectors.counting()));
        Map<Long, Long> courseCounts = courseRepository.findAll().stream()
                .filter(c -> c.getInstructorId() != null)
                .collect(Collectors.groupingBy(Course::getInstructorId, Collectors.counting()));
        return toAdminUserDto(target, usersById, studentsById, instructorsById, affiliatesById, enrollmentCounts, courseCounts);
    }

    @Transactional
    public AdminUserDto approveUser(Long targetUserId, Long adminUserId, String reason) {
        RbacUser user = findUserOrThrow(targetUserId);
        if (user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot approve a removed user. Restore the account first.");
        }
        String prev = stateLabel(user);
        user.setApprovalStatus("APPROVED");
        user.setApprovedBy(adminUserId);
        user.setApprovedAt(LocalDateTime.now());
        user.setRejectionReason(null);
        rbacUserRepository.save(user);

        syncAffiliateStatus(user, Affiliate.STATUS_APPROVED);
        recordAudit(adminUserId, "USER_APPROVED", "USER", targetUserId, prev, stateLabel(user), reason);
        return getUserDetail(targetUserId);
    }

    @Transactional
    public AdminUserDto rejectUser(Long targetUserId, Long adminUserId, String reason) {
        RbacUser user = findUserOrThrow(targetUserId);
        guardAdminSelfOrPeer(user, adminUserId, "reject");

        String prev = stateLabel(user);
        String cleanReason = normalizeReason(reason, "Application rejected by administrator.");
        user.setApprovalStatus("REJECTED");
        user.setApprovedBy(adminUserId);
        user.setApprovedAt(LocalDateTime.now());
        user.setRejectionReason(cleanReason);
        user.setTokenVersion(user.getTokenVersion() + 1);
        rbacUserRepository.save(user);

        syncAffiliateStatus(user, Affiliate.STATUS_SUSPENDED);
        recordAudit(adminUserId, "USER_REJECTED", "USER", targetUserId, prev, stateLabel(user), cleanReason);
        return getUserDetail(targetUserId);
    }

    @Transactional
    public AdminUserDto suspendUser(Long targetUserId, Long adminUserId, String reason) {
        RbacUser user = findUserOrThrow(targetUserId);
        guardAdminSelfOrPeer(user, adminUserId, "suspend");

        String prev = stateLabel(user);
        String cleanReason = normalizeReason(reason, "Account suspended by administrator.");
        user.setAccountStatus("SUSPENDED");
        user.setStatusReason(cleanReason);
        user.setStatusUpdatedBy(adminUserId);
        user.setStatusUpdatedAt(LocalDateTime.now());
        user.setTokenVersion(user.getTokenVersion() + 1);
        rbacUserRepository.save(user);

        syncAffiliateStatus(user, Affiliate.STATUS_SUSPENDED);
        recordAudit(adminUserId, "USER_SUSPENDED", "USER", targetUserId, prev, stateLabel(user), cleanReason);
        return getUserDetail(targetUserId);
    }

    @Transactional
    public AdminUserDto deactivateUser(Long targetUserId, Long adminUserId, String reason) {
        RbacUser user = findUserOrThrow(targetUserId);
        guardAdminSelfOrPeer(user, adminUserId, "deactivate");

        String prev = stateLabel(user);
        String cleanReason = normalizeReason(reason, "Account deactivated by administrator.");
        user.setAccountStatus("DEACTIVATED");
        user.setStatusReason(cleanReason);
        user.setStatusUpdatedBy(adminUserId);
        user.setStatusUpdatedAt(LocalDateTime.now());
        user.setTokenVersion(user.getTokenVersion() + 1);
        rbacUserRepository.save(user);

        syncAffiliateStatus(user, Affiliate.STATUS_SUSPENDED);
        recordAudit(adminUserId, "USER_DEACTIVATED", "USER", targetUserId, prev, stateLabel(user), cleanReason);
        return getUserDetail(targetUserId);
    }

    @Transactional
    public AdminUserDto restoreUser(Long targetUserId, Long adminUserId, String reason) {
        RbacUser user = findUserOrThrow(targetUserId);
        String prev = stateLabel(user);
        String cleanReason = normalizeReason(reason, "Account restored by administrator.");

        user.setAccountStatus("ACTIVE");
        user.setDeletedAt(null);
        user.setStatusReason(cleanReason);
        user.setStatusUpdatedBy(adminUserId);
        user.setStatusUpdatedAt(LocalDateTime.now());
        rbacUserRepository.save(user);

        if ("APPROVED".equalsIgnoreCase(user.getApprovalStatus())) {
            syncAffiliateStatus(user, Affiliate.STATUS_APPROVED);
        }
        recordAudit(adminUserId, "USER_RESTORED", "USER", targetUserId, prev, stateLabel(user), cleanReason);
        return getUserDetail(targetUserId);
    }

    /**
     * Safely removes a student, instructor, or affiliate via soft-deletion so financial,
     * academic (enrollments, invoices, payments, courses), and audit records remain intact.
     */
    @Transactional
    public AdminUserDto removeUserSafely(Long targetUserId, Long adminUserId, String reason) {
        RbacUser user = findUserOrThrow(targetUserId);
        guardAdminSelfOrPeer(user, adminUserId, "remove");

        String prev = stateLabel(user);
        String cleanReason = normalizeReason(reason, "Account soft-removed by administrator (records preserved).");
        LocalDateTime now = LocalDateTime.now();

        user.setAccountStatus("DEACTIVATED");
        user.setDeletedAt(now);
        user.setStatusReason(cleanReason);
        user.setStatusUpdatedBy(adminUserId);
        user.setStatusUpdatedAt(now);
        user.setTokenVersion(user.getTokenVersion() + 1);
        rbacUserRepository.save(user);

        syncAffiliateStatus(user, Affiliate.STATUS_SUSPENDED);
        recordAudit(adminUserId, "USER_REMOVED", "USER", targetUserId, prev, stateLabel(user) + ":DELETED", cleanReason);
        return getUserDetail(targetUserId);
    }

    @Transactional(readOnly = true)
    public List<AdminCourseDto> listCourses(String approvalStatus, String search) {
        List<Course> courses = courseRepository.findAll();
        Map<Long, RbacUser> usersById = rbacUserRepository.findAll().stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, Long> enrollmentCounts = enrollmentRepository.findAll().stream()
                .collect(Collectors.groupingBy(Enrollment::getCourseId, Collectors.counting()));

        String statusFilter = normalizeFilter(approvalStatus);
        String searchLower = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        return courses.stream()
                .sorted(Comparator.comparing(Course::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .filter(c -> statusFilter == null || statusFilter.equalsIgnoreCase(c.getApprovalStatus()))
                .filter(c -> searchLower.isEmpty()
                        || (c.getTitle() != null && c.getTitle().toLowerCase(Locale.ROOT).contains(searchLower))
                        || (c.getLevel() != null && c.getLevel().toLowerCase(Locale.ROOT).contains(searchLower))
                        || String.valueOf(c.getCourseId()).equals(searchLower))
                .map(c -> toAdminCourseDto(c, usersById, enrollmentCounts))
                .toList();
    }

    @Transactional
    public AdminCourseDto approveCourse(Long courseId, Long adminUserId, String reason) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found: " + courseId));
        String prev = course.getApprovalStatus();
        LocalDateTime now = LocalDateTime.now();

        course.setApprovalStatus(Course.APPROVAL_APPROVED);
        course.setApprovedBy(adminUserId);
        course.setApprovedAt(now);
        if (course.getPublishedAt() == null) {
            course.setPublishedAt(now);
        }
        course.setIsActive(Boolean.TRUE);
        course.setRejectionReason(null);
        course.setUpdatedAt(now);
        courseRepository.save(course);

        CourseReviewHistory history = new CourseReviewHistory();
        history.setCourseId(courseId);
        history.setReviewerUserId(adminUserId);
        history.setDecision("APPROVED");
        history.setNotes(normalizeReason(reason, "Approved by administrator."));
        courseReviewHistoryRepository.save(history);

        recordAudit(adminUserId, "COURSE_APPROVED", "COURSE", courseId, prev, Course.APPROVAL_APPROVED, reason);

        Map<Long, RbacUser> usersById = rbacUserRepository.findAll().stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, Long> enrollmentCounts = enrollmentRepository.findAll().stream()
                .collect(Collectors.groupingBy(Enrollment::getCourseId, Collectors.counting()));
        return toAdminCourseDto(course, usersById, enrollmentCounts);
    }

    @Transactional
    public AdminCourseDto rejectCourse(Long courseId, Long adminUserId, String reason) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found: " + courseId));
        String prev = course.getApprovalStatus();
        String cleanReason = normalizeReason(reason, "Course submission rejected by administrator.");
        LocalDateTime now = LocalDateTime.now();

        course.setApprovalStatus(Course.APPROVAL_REJECTED);
        course.setApprovedBy(adminUserId);
        course.setApprovedAt(now);
        course.setRejectionReason(cleanReason);
        course.setUpdatedAt(now);
        courseRepository.save(course);

        CourseReviewHistory history = new CourseReviewHistory();
        history.setCourseId(courseId);
        history.setReviewerUserId(adminUserId);
        history.setDecision("REJECTED");
        history.setNotes(cleanReason);
        courseReviewHistoryRepository.save(history);

        recordAudit(adminUserId, "COURSE_REJECTED", "COURSE", courseId, prev, Course.APPROVAL_REJECTED, cleanReason);

        Map<Long, RbacUser> usersById = rbacUserRepository.findAll().stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, Long> enrollmentCounts = enrollmentRepository.findAll().stream()
                .collect(Collectors.groupingBy(Enrollment::getCourseId, Collectors.counting()));
        return toAdminCourseDto(course, usersById, enrollmentCounts);
    }

    @Transactional(readOnly = true)
    public List<CourseRevisionDto> listCourseRevisions(String status) {
        if (courseRevisionRepository == null) return List.of();
        String statusFilter = normalizeFilter(status);
        List<CourseRevision> revisions = statusFilter != null
                ? courseRevisionRepository.findByStatusOrderBySubmittedAtDesc(statusFilter)
                : courseRevisionRepository.findAllByOrderBySubmittedAtDesc();
        Map<Long, Course> coursesById = courseRepository.findAll().stream()
                .collect(Collectors.toMap(Course::getCourseId, Function.identity(), (a, b) -> a));
        Map<Long, RbacUser> usersById = rbacUserRepository.findAll().stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));

        return revisions.stream()
                .map(rev -> CourseService.toRevisionDto(coursesById.get(rev.getCourseId()), rev, usersById))
                .toList();
    }

    /** Atomically promotes a staged course revision onto the live published course row. */
    @Transactional
    public CourseRevisionDto approveCourseRevision(Long revisionId, Long adminUserId, String notes) {
        if (courseRevisionRepository == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Revision repository unavailable.");
        }
        CourseRevision revision = courseRevisionRepository.findById(revisionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course revision not found: " + revisionId));
        if (!CourseRevision.STATUS_PENDING_REVIEW.equalsIgnoreCase(revision.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Revision is no longer pending review (" + revision.getStatus() + ").");
        }
        Course course = courseRepository.findById(revision.getCourseId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found: " + revision.getCourseId()));

        LocalDateTime now = LocalDateTime.now();
        String prevSummary = course.getTitle() + " ($" + course.getPrice() + ")";
        String cleanNotes = normalizeReason(notes, "Staged revision approved and promoted to live course.");

        // Atomically apply proposed edits onto the live course
        course.setTitle(revision.getProposedTitle());
        course.setDescription(revision.getProposedDescription());
        course.setLevel(revision.getProposedLevel());
        course.setPrice(revision.getProposedPrice());
        course.setPendingRevisionStatus(Course.REVISION_APPROVED);
        course.setApprovedBy(adminUserId);
        course.setApprovedAt(now);
        course.setUpdatedAt(now);
        courseRepository.save(course);

        revision.setStatus(CourseRevision.STATUS_APPROVED);
        revision.setReviewedBy(adminUserId);
        revision.setReviewedAt(now);
        revision.setReviewNotes(cleanNotes);
        courseRevisionRepository.save(revision);

        CourseReviewHistory history = new CourseReviewHistory();
        history.setCourseId(course.getCourseId());
        history.setReviewerUserId(adminUserId);
        history.setDecision("REVISION_APPROVED");
        history.setNotes(cleanNotes);
        courseReviewHistoryRepository.save(history);

        String newSummary = course.getTitle() + " ($" + course.getPrice() + ")";
        recordAudit(adminUserId, "COURSE_REVISION_APPROVED", "COURSE", course.getCourseId(), prevSummary, newSummary, cleanNotes);

        Map<Long, RbacUser> usersById = rbacUserRepository.findAll().stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));
        return CourseService.toRevisionDto(course, revision, usersById);
    }

    /** Rejects a staged course revision while leaving the live published course completely intact. */
    @Transactional
    public CourseRevisionDto rejectCourseRevision(Long revisionId, Long adminUserId, String reason) {
        if (courseRevisionRepository == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Revision repository unavailable.");
        }
        CourseRevision revision = courseRevisionRepository.findById(revisionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course revision not found: " + revisionId));
        if (!CourseRevision.STATUS_PENDING_REVIEW.equalsIgnoreCase(revision.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Revision is no longer pending review (" + revision.getStatus() + ").");
        }
        Course course = courseRepository.findById(revision.getCourseId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found: " + revision.getCourseId()));

        LocalDateTime now = LocalDateTime.now();
        String cleanReason = normalizeReason(reason, "Staged course revision rejected by administrator.");

        revision.setStatus(CourseRevision.STATUS_REJECTED);
        revision.setReviewedBy(adminUserId);
        revision.setReviewedAt(now);
        revision.setReviewNotes(cleanReason);
        courseRevisionRepository.save(revision);

        // Live course fields stay completely untouched; only pendingRevisionStatus updates
        course.setPendingRevisionStatus(Course.REVISION_REJECTED);
        course.setUpdatedAt(now);
        courseRepository.save(course);

        CourseReviewHistory history = new CourseReviewHistory();
        history.setCourseId(course.getCourseId());
        history.setReviewerUserId(adminUserId);
        history.setDecision("REVISION_REJECTED");
        history.setNotes(cleanReason);
        courseReviewHistoryRepository.save(history);

        recordAudit(adminUserId, "COURSE_REVISION_REJECTED", "COURSE", course.getCourseId(),
                CourseRevision.STATUS_PENDING_REVIEW, CourseRevision.STATUS_REJECTED, cleanReason);

        Map<Long, RbacUser> usersById = rbacUserRepository.findAll().stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));
        return CourseService.toRevisionDto(course, revision, usersById);
    }

    @Transactional(readOnly = true)
    public List<AdminEnrollmentDto> listEnrollments(String status) {
        String statusFilter = normalizeFilter(status);
        Map<Long, RbacUser> usersById = rbacUserRepository.findAll().stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, Course> coursesById = courseRepository.findAll().stream()
                .collect(Collectors.toMap(Course::getCourseId, Function.identity(), (a, b) -> a));

        return enrollmentRepository.findAll().stream()
                .sorted(Comparator.comparing(Enrollment::getEnrolledDate, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Enrollment::getEnrollmentId, Comparator.nullsLast(Comparator.reverseOrder())))
                .filter(e -> statusFilter == null || statusFilter.equalsIgnoreCase(e.getStatus()))
                .map(e -> {
                    RbacUser student = usersById.get(e.getStudentId());
                    Course course = coursesById.get(e.getCourseId());
                    return new AdminEnrollmentDto(
                            e.getEnrollmentId(),
                            e.getStudentId(),
                            student != null ? student.getName() : "Student #" + e.getStudentId(),
                            student != null ? student.getEmail() : "",
                            e.getCourseId(),
                            course != null ? course.getTitle() : "Course #" + e.getCourseId(),
                            course != null ? course.getPrice() : BigDecimal.ZERO,
                            e.getStatus(),
                            e.getEnrolledDate()
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentHistoryDto> listPayments(String status) {
        String statusFilter = normalizeFilter(status);
        return paymentRepository.findPaymentHistory(null).stream()
                .filter(p -> statusFilter == null || statusFilter.equalsIgnoreCase(p.getPaymentStatus()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AdminAuditLogDto> listAuditLogs(String action, String targetType, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        PageRequest page = PageRequest.of(0, safeLimit);

        String actionFilter = normalizeFilter(action);
        String targetFilter = normalizeFilter(targetType);

        List<AdminAuditLog> logs;
        if (actionFilter != null && targetFilter != null) {
            logs = auditLogRepository.findByActionAndTargetTypeOrderByCreatedAtDescAuditIdDesc(actionFilter, targetFilter, page);
        } else if (actionFilter != null) {
            logs = auditLogRepository.findByActionOrderByCreatedAtDescAuditIdDesc(actionFilter, page);
        } else if (targetFilter != null) {
            logs = auditLogRepository.findByTargetTypeOrderByCreatedAtDescAuditIdDesc(targetFilter, page);
        } else {
            logs = auditLogRepository.findAllByOrderByCreatedAtDescAuditIdDesc(page);
        }

        Map<Long, RbacUser> usersById = rbacUserRepository.findAll().stream()
                .collect(Collectors.toMap(RbacUser::getUserId, Function.identity(), (a, b) -> a));

        return logs.stream()
                .map(log -> {
                    RbacUser actor = log.getAdminUserId() != null ? usersById.get(log.getAdminUserId()) : null;
                    return new AdminAuditLogDto(
                            log.getAuditId(),
                            log.getAdminUserId(),
                            actor != null ? actor.getName() : "System",
                            actor != null ? actor.getEmail() : "",
                            log.getAction(),
                            log.getTargetType(),
                            log.getTargetId(),
                            log.getPreviousState(),
                            log.getNewState(),
                            log.getReason(),
                            log.getCreatedAt()
                    );
                })
                .toList();
    }

    // ---- helpers ----

    private void guardAdminSelfOrPeer(RbacUser target, Long adminUserId, String verb) {
        if (target.getUserId().equals(adminUserId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Administrators cannot " + verb + " their own account.");
        }
        if ("ADMIN".equalsIgnoreCase(target.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cannot " + verb + " an administrator account via user management.");
        }
    }

    private void syncAffiliateStatus(RbacUser user, String affiliateStatus) {
        if (!"AFFILIATE".equalsIgnoreCase(user.getRole())) {
            return;
        }
        affiliateRepository.findById(user.getUserId()).ifPresent(aff -> {
            aff.setStatus(affiliateStatus);
            affiliateRepository.save(aff);
        });
    }

    private void recordAudit(
            Long adminUserId,
            String action,
            String targetType,
            Long targetId,
            String previousState,
            String newState,
            String reason
    ) {
        AdminAuditLog log = new AdminAuditLog();
        log.setAdminUserId(adminUserId);
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setPreviousState(previousState);
        log.setNewState(newState);
        log.setReason(reason != null && !reason.isBlank() ? reason.trim() : null);
        auditLogRepository.save(log);
    }

    private RbacUser findUserOrThrow(Long userId) {
        return rbacUserRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: " + userId));
    }

    private long countByRole(List<RbacUser> users, String role) {
        return users.stream().filter(u -> role.equalsIgnoreCase(u.getRole())).count();
    }

    private String stateLabel(RbacUser u) {
        return u.getRole() + ":" + u.getApprovalStatus() + ":" + u.getAccountStatus();
    }

    private String normalizeFilter(String value) {
        if (value == null || value.isBlank() || "ALL".equalsIgnoreCase(value.trim())) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeReason(String reason, String fallback) {
        return (reason == null || reason.isBlank()) ? fallback : reason.trim();
    }

    private record StudentSubtype(String major, String level, Integer rewardPoints) {}
    private record InstructorSubtype(String bio, BigDecimal avgRating) {}

    private Map<Long, StudentSubtype> loadStudentSubtypes() {
        Map<Long, StudentSubtype> map = new HashMap<>();
        if (jdbcTemplate == null) return map;
        try {
            jdbcTemplate.query(
                    "SELECT user_id, major, level, reward_points FROM students",
                    rs -> {
                        map.put(rs.getLong("user_id"), new StudentSubtype(
                                rs.getString("major"),
                                rs.getString("level"),
                                rs.getInt("reward_points")
                        ));
                    }
            );
        } catch (Exception ignored) {
            // Subtype enrichment is best-effort when running isolated unit mocks
        }
        return map;
    }

    private Map<Long, InstructorSubtype> loadInstructorSubtypes() {
        Map<Long, InstructorSubtype> map = new HashMap<>();
        if (jdbcTemplate == null) return map;
        try {
            jdbcTemplate.query(
                    "SELECT user_id, bio, avg_rating FROM instructors",
                    rs -> {
                        map.put(rs.getLong("user_id"), new InstructorSubtype(
                                rs.getString("bio"),
                                rs.getBigDecimal("avg_rating")
                        ));
                    }
            );
        } catch (Exception ignored) {
            // Subtype enrichment is best-effort when running isolated unit mocks
        }
        return map;
    }

    private AdminUserDto toAdminUserDto(
            RbacUser u,
            Map<Long, RbacUser> usersById,
            Map<Long, StudentSubtype> studentsById,
            Map<Long, InstructorSubtype> instructorsById,
            Map<Long, Affiliate> affiliatesById,
            Map<Long, Long> enrollmentCounts,
            Map<Long, Long> courseCounts
    ) {
        RbacUser approver = u.getApprovedBy() != null ? usersById.get(u.getApprovedBy()) : null;
        StudentSubtype stu = studentsById.get(u.getUserId());
        InstructorSubtype inst = instructorsById.get(u.getUserId());
        Affiliate aff = affiliatesById.get(u.getUserId());

        return new AdminUserDto(
                u.getUserId(),
                u.getName(),
                u.getEmail(),
                u.getPhone(),
                u.getRole(),
                u.getApprovalStatus(),
                u.getAccountStatus(),
                u.getApprovedBy(),
                approver != null ? approver.getName() : null,
                u.getApprovedAt(),
                u.getRejectionReason(),
                u.getStatusReason(),
                u.getStatusUpdatedBy(),
                u.getStatusUpdatedAt(),
                u.getDeletedAt(),
                u.getCreatedAt(),
                stu != null ? stu.major() : null,
                stu != null ? stu.level() : null,
                stu != null ? stu.rewardPoints() : null,
                inst != null ? inst.bio() : null,
                inst != null ? inst.avgRating() : null,
                aff != null ? aff.getReferralCode() : null,
                aff != null ? aff.getStatus() : null,
                enrollmentCounts.getOrDefault(u.getUserId(), 0L),
                courseCounts.getOrDefault(u.getUserId(), 0L)
        );
    }

    private AdminCourseDto toAdminCourseDto(
            Course c,
            Map<Long, RbacUser> usersById,
            Map<Long, Long> enrollmentCounts
    ) {
        RbacUser instructor = c.getInstructorId() != null ? usersById.get(c.getInstructorId()) : null;
        RbacUser approver = c.getApprovedBy() != null ? usersById.get(c.getApprovedBy()) : null;
        CourseRevisionDto pendingRevision = null;
        if (courseRevisionRepository != null) {
            pendingRevision = courseRevisionRepository
                    .findFirstByCourseIdAndStatusOrderBySubmittedAtDesc(c.getCourseId(), CourseRevision.STATUS_PENDING_REVIEW)
                    .map(rev -> CourseService.toRevisionDto(c, rev, usersById))
                    .orElse(null);
        }
        return new AdminCourseDto(
                c.getCourseId(),
                c.getInstructorId(),
                instructor != null ? instructor.getName() : "Instructor #" + c.getInstructorId(),
                instructor != null ? instructor.getEmail() : "",
                c.getTitle(),
                c.getDescription(),
                c.getLevel(),
                c.getPrice(),
                c.getApprovalStatus(),
                c.getApprovedBy(),
                approver != null ? approver.getName() : null,
                c.getApprovedAt(),
                c.getRejectionReason(),
                enrollmentCounts.getOrDefault(c.getCourseId(), 0L),
                c.getCreatedAt(),
                c.getUpdatedAt(),
                Boolean.TRUE.equals(c.getIsActive()),
                c.getSubmittedAt(),
                c.getPublishedAt(),
                c.getPendingRevisionStatus(),
                pendingRevision
        );
    }
}
