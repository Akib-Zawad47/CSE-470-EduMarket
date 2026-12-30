package com.team.edumarket.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.*;
import com.team.edumarket.repository.*;
import com.team.edumarket.security.TokenService;
import com.team.edumarket.service.AdminProvisioningService.ProvisionResult;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class AdminProvisioningAndPortalServiceTest {

    @Mock private RbacUserRepository rbacUserRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private AffiliateRepository affiliateRepository;
    @Mock private AdminAuditLogRepository auditLogRepository;
    @Mock private CourseReviewHistoryRepository courseReviewHistoryRepository;

    private PasswordEncoder passwordEncoder;
    private AdminProvisioningService provisioningService;
    private AdminPortalService adminPortalService;
    private RbacAuthService rbacAuthService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        TokenService tokenService = new TokenService("phase2-unit-test-256-bit-signing-key-edumarket-0123456789", 3600);
        provisioningService = new AdminProvisioningService(rbacUserRepository, auditLogRepository, passwordEncoder);
        adminPortalService = new AdminPortalService(
                rbacUserRepository,
                courseRepository,
                enrollmentRepository,
                paymentRepository,
                affiliateRepository,
                auditLogRepository,
                courseReviewHistoryRepository,
                null
        );
        rbacAuthService = new RbacAuthService(rbacUserRepository, passwordEncoder, tokenService, true);
    }

    @Test
    void initialAdminProvisioningCreatesBcryptAdminAndAuditLog() {
        when(rbacUserRepository.findByEmailIgnoreCase("admin@edumarket.test")).thenReturn(Optional.empty());
        when(rbacUserRepository.existsByRoleIgnoreCase("ADMIN")).thenReturn(false);
        when(rbacUserRepository.save(any(RbacUser.class))).thenAnswer(inv -> {
            RbacUser u = inv.getArgument(0);
            u.setUserId(1L);
            return u;
        });

        ProvisionResult res = provisioningService.provisionInitialAdmin(
                "Root Admin", "Admin@edumarket.test", "SuperSecretAdmin123!", "01700000001"
        );

        assertEquals(ProvisionResult.CREATED, res);
        ArgumentCaptor<RbacUser> userCap = ArgumentCaptor.forClass(RbacUser.class);
        verify(rbacUserRepository).save(userCap.capture());
        assertEquals("ADMIN", userCap.getValue().getRole());
        assertEquals("APPROVED", userCap.getValue().getApprovalStatus());
        assertEquals("ACTIVE", userCap.getValue().getAccountStatus());
        assertTrue(RbacAuthService.isBcryptHash(userCap.getValue().getPasswordHash()));
        assertTrue(passwordEncoder.matches("SuperSecretAdmin123!", userCap.getValue().getPasswordHash()));
        verify(rbacUserRepository).insertAdminSubtype(1L);
        verify(auditLogRepository).save(argThat(log -> "ADMIN_PROVISIONED".equals(log.getAction())));
    }

    @Test
    void initialAdminProvisioningPreservesExistingAdminPasswordAndRefusesNonAdminPromotion() {
        String originalHash = passwordEncoder.encode("ExistingAdminPass!");
        RbacUser existingAdmin = user(1L, "Admin", "admin@edumarket.test", "ADMIN", "APPROVED", "ACTIVE", originalHash);
        when(rbacUserRepository.findByEmailIgnoreCase("admin@edumarket.test")).thenReturn(Optional.of(existingAdmin));

        ProvisionResult preserved = provisioningService.provisionInitialAdmin(
                "Root Admin", "admin@edumarket.test", "DifferentPassword999!", null
        );
        assertEquals(ProvisionResult.ALREADY_EXISTS_PRESERVED, preserved);
        assertEquals(originalHash, existingAdmin.getPasswordHash(), "Existing admin password hash must NOT be overwritten");

        // Refuse promoting an existing student to ADMIN
        RbacUser existingStudent = user(4L, "Tanvir", "tanvir@edumarket.test", "STUDENT", "APPROVED", "ACTIVE", originalHash);
        when(rbacUserRepository.findByEmailIgnoreCase("tanvir@edumarket.test")).thenReturn(Optional.of(existingStudent));

        ProvisionResult refused = provisioningService.provisionInitialAdmin(
                "Try Promote", "tanvir@edumarket.test", "AnotherPass123!", null
        );
        assertEquals(ProvisionResult.REFUSED_NON_ADMIN_CONFLICT, refused);
        assertEquals("STUDENT", existingStudent.getRole());
    }

    @Test
    void newRegistrationsStartPendingAndCannotLoginUntilApproved() {
        when(rbacUserRepository.existsByEmailIgnoreCase("pending.student@edumarket.test")).thenReturn(false);
        when(rbacUserRepository.save(any(RbacUser.class))).thenAnswer(inv -> {
            RbacUser u = inv.getArgument(0);
            u.setUserId(50L);
            return u;
        });

        AuthResponse reg = rbacAuthService.register(new RegisterRequest(
                "Pending Student", "pending.student@edumarket.test", "StrongPass123!", null, "STUDENT", "CSE", "UG", null, null
        ));
        assertNull(reg.token(), "Pending users must NOT receive an active JWT upon registration");
        assertEquals("PENDING", reg.approvalStatus());

        RbacUser savedPending = user(50L, "Pending Student", "pending.student@edumarket.test", "STUDENT",
                "PENDING", "ACTIVE", passwordEncoder.encode("StrongPass123!"));
        when(rbacUserRepository.findByEmailIgnoreCase("pending.student@edumarket.test")).thenReturn(Optional.of(savedPending));

        ResponseStatusException loginEx = assertThrows(ResponseStatusException.class,
                () -> rbacAuthService.login(new LoginRequest("pending.student@edumarket.test", "StrongPass123!")));
        assertEquals(HttpStatus.FORBIDDEN, loginEx.getStatusCode());
    }

    @Test
    void approveAndRejectWorkForStudentTeacherAndAffiliateWithAuditLogs() {
        RbacUser admin = user(1L, "Admin", "admin@edumarket.test", "ADMIN", "APPROVED", "ACTIVE", "hash");
        RbacUser student = user(10L, "Stu", "stu@test.com", "STUDENT", "PENDING", "ACTIVE", "hash");
        RbacUser teacher = user(11L, "Teach", "teach@test.com", "INSTRUCTOR", "PENDING", "ACTIVE", "hash");
        RbacUser affUser = user(12L, "Aff", "aff@test.com", "AFFILIATE", "PENDING", "ACTIVE", "hash");
        Affiliate affiliate = new Affiliate();
        affiliate.setUserId(12L);
        affiliate.setReferralCode("AFF12");
        affiliate.setStatus(Affiliate.STATUS_PENDING);

        when(rbacUserRepository.findById(10L)).thenReturn(Optional.of(student));
        when(rbacUserRepository.findById(11L)).thenReturn(Optional.of(teacher));
        when(rbacUserRepository.findById(12L)).thenReturn(Optional.of(affUser));
        when(rbacUserRepository.findAll()).thenReturn(List.of(admin, student, teacher, affUser));
        when(affiliateRepository.findById(12L)).thenReturn(Optional.of(affiliate));
        when(affiliateRepository.findAll()).thenReturn(List.of(affiliate));
        when(enrollmentRepository.findAll()).thenReturn(List.of());
        when(courseRepository.findAll()).thenReturn(List.of());

        // Approve student
        AdminUserDto approvedStu = adminPortalService.approveUser(10L, 1L, "Verified student ID");
        assertEquals("APPROVED", approvedStu.approvalStatus());
        assertEquals(1L, student.getApprovedBy());
        assertNotNull(student.getApprovedAt());

        // Reject teacher
        AdminUserDto rejectedTeacher = adminPortalService.rejectUser(11L, 1L, "Incomplete credentials");
        assertEquals("REJECTED", rejectedTeacher.approvalStatus());
        assertEquals("Incomplete credentials", teacher.getRejectionReason());
        assertEquals(1, teacher.getTokenVersion());

        // Approve affiliate -> syncs affiliates.status to APPROVED
        AdminUserDto approvedAff = adminPortalService.approveUser(12L, 1L, "Partner verified");
        assertEquals("APPROVED", approvedAff.approvalStatus());
        assertEquals(Affiliate.STATUS_APPROVED, affiliate.getStatus());

        // Reject affiliate -> syncs affiliates.status to SUSPENDED
        AdminUserDto rejectedAff = adminPortalService.rejectUser(12L, 1L, "Policy mismatch");
        assertEquals("REJECTED", rejectedAff.approvalStatus());
        assertEquals(Affiliate.STATUS_SUSPENDED, affiliate.getStatus());

        verify(auditLogRepository, times(4)).save(any(AdminAuditLog.class));
    }

    @Test
    void suspendRestoreAndSafeRemoveInvalidateTokensAndProtectAdminSelf() {
        RbacUser admin = user(1L, "Admin", "admin@edumarket.test", "ADMIN", "APPROVED", "ACTIVE", "hash");
        RbacUser student = user(20L, "Bob", "bob@test.com", "STUDENT", "APPROVED", "ACTIVE", "hash");

        when(rbacUserRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(rbacUserRepository.findById(20L)).thenReturn(Optional.of(student));
        when(rbacUserRepository.findAll()).thenReturn(List.of(admin, student));
        when(affiliateRepository.findAll()).thenReturn(List.of());
        when(enrollmentRepository.findAll()).thenReturn(List.of());
        when(courseRepository.findAll()).thenReturn(List.of());

        // Admin cannot suspend or remove themselves
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> adminPortalService.suspendUser(1L, 1L, "oops")).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> adminPortalService.removeUserSafely(1L, 1L, "oops")).getStatusCode());

        // Suspend bumps tokenVersion
        AdminUserDto suspended = adminPortalService.suspendUser(20L, 1L, "Abuse");
        assertEquals("SUSPENDED", suspended.accountStatus());
        assertEquals(1, student.getTokenVersion());

        // Restore resets ACTIVE
        AdminUserDto restored = adminPortalService.restoreUser(20L, 1L, "Appeal accepted");
        assertEquals("ACTIVE", restored.accountStatus());
        assertNull(student.getDeletedAt());

        // Safe remove soft-deletes & bumps tokenVersion without deleting DB record
        AdminUserDto removed = adminPortalService.removeUserSafely(20L, 1L, "Account closure");
        assertEquals("DEACTIVATED", removed.accountStatus());
        assertNotNull(student.getDeletedAt());
        assertEquals(2, student.getTokenVersion());
        verify(rbacUserRepository, never()).delete(any());
        verify(rbacUserRepository, never()).deleteById(any());
    }

    @Test
    void databaseMigrationFilesAreNonDestructiveAndCompatible() throws Exception {
        Path v1 = Path.of("..", "database", "migrations", "V1__phase1_auth_security_foundation.sql");
        Path v2 = Path.of("..", "database", "migrations", "V2__phase2_admin_portal_and_approvals.sql");
        assertTrue(Files.exists(v1), "V1 migration must exist");
        assertTrue(Files.exists(v2), "V2 migration must exist");

        String v2Sql = Files.readString(v2);
        String upper = v2Sql.toUpperCase();
        assertFalse(upper.contains("DROP TABLE"), "Migration must not drop tables");
        assertFalse(upper.contains("TRUNCATE "), "Migration must not truncate tables");
        assertFalse(upper.contains("DELETE FROM "), "Migration must not delete existing data");
        assertTrue(v2Sql.contains("CREATE TABLE IF NOT EXISTS admin_audit_logs"));
        assertTrue(v2Sql.contains("CREATE TABLE IF NOT EXISTS course_review_history"));
        assertTrue(v2Sql.contains("ADD COLUMN IF NOT EXISTS approved_by"));
        assertTrue(v2Sql.contains("ADD COLUMN IF NOT EXISTS approval_status"));
    }

    private RbacUser user(Long id, String name, String email, String role,
                          String approval, String account, String hash) {
        RbacUser u = new RbacUser();
        u.setUserId(id);
        u.setName(name);
        u.setEmail(email);
        u.setRole(role);
        u.setApprovalStatus(approval);
        u.setAccountStatus(account);
        u.setPasswordHash(hash);
        u.setTokenVersion(0);
        return u;
    }
}
