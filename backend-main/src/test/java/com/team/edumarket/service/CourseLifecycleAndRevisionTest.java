package com.team.edumarket.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.*;
import com.team.edumarket.repository.*;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class CourseLifecycleAndRevisionTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseRevisionRepository courseRevisionRepository;
    @Mock private CourseReviewHistoryRepository courseReviewHistoryRepository;
    @Mock private RbacUserRepository rbacUserRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private AffiliateRepository affiliateRepository;
    @Mock private AdminAuditLogRepository auditLogRepository;
    @Mock private RecommendationRepository recommendationRepository;
    @Mock private PromotionRepository promotionRepository;
    @Mock private StudentAccountRepository studentAccountRepository;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private FunnelEventRepository funnelEventRepository;
    @Mock private CheckoutDiscountService checkoutDiscountService;
    @Mock private PaymentGatewayService paymentGatewayService;
    @Mock private InvoiceService invoiceService;

    private CourseService courseService;
    private AdminPortalService adminPortalService;
    private RecommendationService recommendationService;
    private DiscountCalculationService discountCalculationService;
    private CheckoutService checkoutService;

    @BeforeEach
    void setUp() {
        courseService = new CourseService(
                courseRepository,
                courseRevisionRepository,
                courseReviewHistoryRepository,
                rbacUserRepository,
                enrollmentRepository,
                null
        );
        adminPortalService = new AdminPortalService(
                rbacUserRepository,
                courseRepository,
                enrollmentRepository,
                paymentRepository,
                affiliateRepository,
                auditLogRepository,
                courseReviewHistoryRepository,
                courseRevisionRepository,
                null
        );
        recommendationService = new RecommendationService(recommendationRepository);
        discountCalculationService = new DiscountCalculationService(courseRepository, promotionRepository);
        checkoutService = new CheckoutService(
                courseRepository,
                promotionRepository,
                studentAccountRepository,
                enrollmentRepository,
                paymentRepository,
                invoiceRepository,
                funnelEventRepository,
                checkoutDiscountService,
                paymentGatewayService,
                invoiceService
        );
    }

    @Test
    void newCourseStartsPendingAndIsHiddenFromPublicCatalogUntilApproved() {
        when(courseRepository.save(any(Course.class))).thenAnswer(inv -> {
            Course c = inv.getArgument(0);
            c.setCourseId(101L);
            return c;
        });
        when(rbacUserRepository.findAll()).thenReturn(List.of(user(2L, "Rahim", "INSTRUCTOR")));
        when(enrollmentRepository.findAll()).thenReturn(List.of());
        when(courseRevisionRepository.findByCourseIdOrderBySubmittedAtDesc(101L)).thenReturn(List.of());

        InstructorCourseDto created = courseService.createCourse(2L, new CourseWriteRequest(
                "Kubernetes Mastery", "Deep dive into K8s", "Advanced", new BigDecimal("5000.00"), true, null
        ));

        assertEquals(Course.APPROVAL_PENDING, created.approvalStatus());
        assertNull(created.publishedAt());
        verify(courseReviewHistoryRepository).save(argThat(h -> "SUBMITTED".equals(h.getDecision())));

        // Public catalog must filter out PENDING, REJECTED, archived, and deleted courses
        Course approved = course(1L, 2L, "Published Web", Course.APPROVAL_APPROVED, true, null);
        Course pending = course(2L, 2L, "Pending Course", Course.APPROVAL_PENDING, true, null);
        Course archived = course(3L, 2L, "Archived Course", Course.APPROVAL_APPROVED, false, null);
        Course deleted = course(4L, 2L, "Deleted Course", Course.APPROVAL_APPROVED, true, LocalDateTime.now());
        when(courseRepository.findAll()).thenReturn(List.of(approved, pending, archived, deleted));

        List<CourseSummaryDto> catalog = courseService.listCourses();
        assertEquals(1, catalog.size());
        assertEquals(1L, catalog.get(0).getCourseId());
        assertEquals("Rahim", catalog.get(0).getInstructorName());
    }

    @Test
    void instructorOwnershipPreventsEditingOrArchivingAnotherInstructorsCourse() {
        Course ownedBy2 = course(10L, 2L, "Spring Boot", Course.APPROVAL_DRAFT, true, null);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(ownedBy2));

        ResponseStatusException editEx = assertThrows(ResponseStatusException.class,
                () -> courseService.updateCourse(10L, 3L, new CourseWriteRequest(
                        "Hijacked Title", "Desc", "Beginner", new BigDecimal("100.00"), false, null
                )));
        assertEquals(HttpStatus.FORBIDDEN, editEx.getStatusCode());

        ResponseStatusException archiveEx = assertThrows(ResponseStatusException.class,
                () -> courseService.archiveCourse(10L, 3L, "unauthorized"));
        assertEquals(HttpStatus.FORBIDDEN, archiveEx.getStatusCode());
    }

    @Test
    void editingApprovedCourseStagesRevisionAndKeepsLiveCourseIntactUntilAdminApproves() {
        Course liveCourse = course(1L, 2L, "Original Live Title", Course.APPROVAL_APPROVED, true, null);
        liveCourse.setPrice(new BigDecimal("4500.00"));
        liveCourse.setDescription("Original description");
        liveCourse.setLevel("Beginner");

        when(courseRepository.findById(1L)).thenReturn(Optional.of(liveCourse));
        when(courseRevisionRepository.findByCourseIdAndStatus(1L, CourseRevision.STATUS_PENDING_REVIEW))
                .thenReturn(List.of());
        when(courseRevisionRepository.save(any(CourseRevision.class))).thenAnswer(inv -> {
            CourseRevision r = inv.getArgument(0);
            if (r.getRevisionId() == null) r.setRevisionId(55L);
            return r;
        });
        when(rbacUserRepository.findAll()).thenReturn(List.of(user(1L, "Admin", "ADMIN"), user(2L, "Rahim", "INSTRUCTOR")));
        when(enrollmentRepository.findAll()).thenReturn(List.of());
        when(courseRevisionRepository.findByCourseIdOrderBySubmittedAtDesc(1L)).thenAnswer(inv -> {
            CourseRevision r = new CourseRevision();
            r.setRevisionId(55L);
            r.setCourseId(1L);
            r.setInstructorId(2L);
            r.setProposedTitle("Updated Pro Title");
            r.setProposedDescription("Updated syllabus");
            r.setProposedLevel("Intermediate");
            r.setProposedPrice(new BigDecimal("5200.00"));
            r.setStatus(CourseRevision.STATUS_PENDING_REVIEW);
            return List.of(r);
        });

        // 1. Instructor proposes substantive edit on APPROVED course
        courseService.updateCourse(1L, 2L, new CourseWriteRequest(
                "Updated Pro Title", "Updated syllabus", "Intermediate", new BigDecimal("5200.00"), true, "Expanded syllabus"
        ));

        // Verify live course was NOT mutated in place!
        assertEquals("Original Live Title", liveCourse.getTitle());
        assertEquals(new BigDecimal("4500.00"), liveCourse.getPrice());
        assertEquals("Beginner", liveCourse.getLevel());
        assertEquals(Course.REVISION_PENDING, liveCourse.getPendingRevisionStatus());

        ArgumentCaptor<CourseRevision> revCap = ArgumentCaptor.forClass(CourseRevision.class);
        verify(courseRevisionRepository).save(revCap.capture());
        CourseRevision staged = revCap.getValue();
        assertEquals(CourseRevision.STATUS_PENDING_REVIEW, staged.getStatus());
        assertEquals("Updated Pro Title", staged.getProposedTitle());
        assertEquals(new BigDecimal("5200.00"), staged.getProposedPrice());

        // 2. Admin approves staged revision -> atomically promotes onto live Course
        when(courseRevisionRepository.findById(55L)).thenReturn(Optional.of(staged));
        CourseRevisionDto promoted = adminPortalService.approveCourseRevision(55L, 1L, "Syllabus verified");

        assertEquals(CourseRevision.STATUS_APPROVED, promoted.status());
        assertEquals("Updated Pro Title", liveCourse.getTitle());
        assertEquals("Updated syllabus", liveCourse.getDescription());
        assertEquals("Intermediate", liveCourse.getLevel());
        assertEquals(new BigDecimal("5200.00"), liveCourse.getPrice());
        assertEquals(Course.REVISION_APPROVED, liveCourse.getPendingRevisionStatus());
        verify(auditLogRepository).save(argThat(a -> "COURSE_REVISION_APPROVED".equals(a.getAction())));
    }

    @Test
    void adminRejectingStagedRevisionLeavesLiveCourseUnchanged() {
        Course liveCourse = course(1L, 2L, "Stable Title", Course.APPROVAL_APPROVED, true, null);
        liveCourse.setPrice(new BigDecimal("4000.00"));

        CourseRevision staged = new CourseRevision();
        staged.setRevisionId(77L);
        staged.setCourseId(1L);
        staged.setInstructorId(2L);
        staged.setProposedTitle("Unverified Title");
        staged.setProposedPrice(new BigDecimal("9999.00"));
        staged.setStatus(CourseRevision.STATUS_PENDING_REVIEW);

        when(courseRevisionRepository.findById(77L)).thenReturn(Optional.of(staged));
        when(courseRepository.findById(1L)).thenReturn(Optional.of(liveCourse));
        when(rbacUserRepository.findAll()).thenReturn(List.of(user(1L, "Admin", "ADMIN"), user(2L, "Rahim", "INSTRUCTOR")));

        CourseRevisionDto rejected = adminPortalService.rejectCourseRevision(77L, 1L, "Price spike unjustified");

        assertEquals(CourseRevision.STATUS_REJECTED, rejected.status());
        assertEquals("Stable Title", liveCourse.getTitle());
        assertEquals(new BigDecimal("4000.00"), liveCourse.getPrice());
        assertEquals(Course.REVISION_REJECTED, liveCourse.getPendingRevisionStatus());
        verify(auditLogRepository).save(argThat(a -> "COURSE_REVISION_REJECTED".equals(a.getAction())));
    }

    @Test
    void checkoutRecommendationsDiscountsAndBroadcastEnforceApprovedActiveCoursesOnly() {
        Course pending = course(20L, 2L, "Unapproved Course", Course.APPROVAL_PENDING, true, null);
        Course archived = course(21L, 2L, "Archived Course", Course.APPROVAL_APPROVED, false, null);
        Course published = course(22L, 2L, "Live Course", Course.APPROVAL_APPROVED, true, null);

        // 1. CheckoutService hard-rejects unapproved & archived courses
        StudentRowProjection stuRow = mock(StudentRowProjection.class);
        when(stuRow.getUserId()).thenReturn(4L);
        when(stuRow.getName()).thenReturn("Tanvir");
        when(stuRow.getEmail()).thenReturn("tanvir@edumarket.test");
        when(stuRow.getRewardPoints()).thenReturn(0);
        when(studentAccountRepository.findStudentRowById(4L)).thenReturn(Optional.of(stuRow));
        when(courseRepository.findAllById(List.of(20L, 21L))).thenReturn(List.of(pending, archived));
        when(enrollmentRepository.findByStudentId(4L)).thenReturn(List.of());
        when(checkoutDiscountService.evaluateCart(any(), any(), any()))
                .thenReturn(new CheckoutDiscountService.DiscountEvaluation(List.of(), BigDecimal.ZERO, BigDecimal.ZERO, List.of()));

        CartPreviewRequest cartReq = new CartPreviewRequest();
        cartReq.setStudentId(4L);
        cartReq.setCourseIds(List.of(20L, 21L));
        CartPreviewResponse preview = checkoutService.previewCart(cartReq);
        assertFalse(preview.valid(), "Cart with unapproved/archived courses must be rejected");
        assertEquals(2, preview.validationErrors().size());

        // 2. RecommendationService hides unapproved & archived courses
        Recommendation r1 = new Recommendation();
        r1.setCourse(pending);
        Recommendation r2 = new Recommendation();
        r2.setCourse(published);
        when(recommendationRepository.findByStudentIdOrderByScoreDesc(4L)).thenReturn(List.of(r1, r2));
        List<Recommendation> filteredRecs = recommendationService.getRecommendationsForStudent(4L);
        assertEquals(1, filteredRecs.size());
        assertEquals(22L, filteredRecs.get(0).getCourse().getCourseId());

        // 3. DiscountCalculationService rejects unapproved courses
        when(courseRepository.findAllById(List.of(20L))).thenReturn(List.of(pending));
        assertThrows(IllegalArgumentException.class,
                () -> discountCalculationService.calculate(4L, List.of(20L), null));

        // 4. AutoBroadcastScanner SQL filters strictly to APPROVED + is_active + approved/published timestamp
        assertTrue(AutoBroadcastScanner.NEW_COURSES_SQL.contains("c.approval_status = 'APPROVED'"));
        assertTrue(AutoBroadcastScanner.NEW_COURSES_SQL.contains("c.is_active = TRUE"));
        assertTrue(AutoBroadcastScanner.NEW_COURSES_SQL.contains("c.deleted_at IS NULL"));
        assertTrue(AutoBroadcastScanner.NEW_COURSES_SQL.contains("COALESCE(c.published_at, c.approved_at)"));
    }

    @Test
    void phase3MigrationIsNonDestructiveAndAvoidsCascadeDeletes() throws Exception {
        Path v3 = Path.of("..", "database", "migrations", "V3__phase3_course_lifecycle_and_reapproval.sql");
        assertTrue(Files.exists(v3), "V3 migration file must exist");
        String sql = Files.readString(v3);
        String upper = sql.toUpperCase();
        assertFalse(upper.contains("DROP TABLE"));
        assertFalse(upper.contains("TRUNCATE "));
        assertFalse(upper.contains("DELETE FROM "));
        assertFalse(upper.contains("ON DELETE CASCADE"), "Phase 3 migration must not use destructive ON DELETE CASCADE");
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS course_revisions"));
        assertTrue(sql.contains("ON DELETE RESTRICT"));
    }

    private Course course(Long id, Long instructorId, String title, String approval, boolean active, LocalDateTime deletedAt) {
        Course c = new Course();
        c.setCourseId(id);
        c.setInstructorId(instructorId);
        c.setTitle(title);
        c.setDescription("Description for " + title);
        c.setLevel("Beginner");
        c.setPrice(new BigDecimal("4000.00"));
        c.setApprovalStatus(approval);
        c.setIsActive(active);
        c.setDeletedAt(deletedAt);
        return c;
    }

    private RbacUser user(Long id, String name, String role) {
        RbacUser u = new RbacUser();
        u.setUserId(id);
        u.setName(name);
        u.setEmail(name.toLowerCase() + "@edumarket.test");
        u.setRole(role);
        return u;
    }
}
