package com.team.edumarket.controller;

import com.team.edumarket.dto.*;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.AdminPortalService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Phase 2 Admin Portal API endpoints.
 * Protected by both SecurityConfig (/api/admin/** -> hasRole("ADMIN")) and @PreAuthorize.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminPortalService adminPortalService;

    public AdminController(AdminPortalService adminPortalService) {
        this.adminPortalService = adminPortalService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<AdminDashboardDto> getDashboard() {
        return ResponseEntity.ok(adminPortalService.getDashboardSummary());
    }

    @GetMapping("/users")
    public ResponseEntity<List<AdminUserDto>> listUsers(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String approvalStatus,
            @RequestParam(required = false) String accountStatus,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean includeDeleted
    ) {
        return ResponseEntity.ok(
                adminPortalService.listUsers(role, approvalStatus, accountStatus, search, includeDeleted)
        );
    }

    @GetMapping("/users/{id}")
    public ResponseEntity<AdminUserDto> getUser(@PathVariable Long id) {
        return ResponseEntity.ok(adminPortalService.getUserDetail(id));
    }

    @PostMapping("/users/{id}/approve")
    public ResponseEntity<AdminUserDto> approveUser(
            @PathVariable Long id,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(adminPortalService.approveUser(id, claims.userId(), reason));
    }

    @PostMapping("/users/{id}/reject")
    public ResponseEntity<AdminUserDto> rejectUser(
            @PathVariable Long id,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(adminPortalService.rejectUser(id, claims.userId(), reason));
    }

    @PostMapping("/users/{id}/suspend")
    public ResponseEntity<AdminUserDto> suspendUser(
            @PathVariable Long id,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(adminPortalService.suspendUser(id, claims.userId(), reason));
    }

    @PostMapping("/users/{id}/deactivate")
    public ResponseEntity<AdminUserDto> deactivateUser(
            @PathVariable Long id,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(adminPortalService.deactivateUser(id, claims.userId(), reason));
    }

    @PostMapping("/users/{id}/restore")
    public ResponseEntity<AdminUserDto> restoreUser(
            @PathVariable Long id,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(adminPortalService.restoreUser(id, claims.userId(), reason));
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<AdminUserDto> removeUser(
            @PathVariable Long id,
            @RequestParam(required = false) String reason,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        return ResponseEntity.ok(adminPortalService.removeUserSafely(id, claims.userId(), reason));
    }

    @GetMapping("/courses")
    public ResponseEntity<List<AdminCourseDto>> listCourses(
            @RequestParam(required = false) String approvalStatus,
            @RequestParam(required = false) String search
    ) {
        return ResponseEntity.ok(adminPortalService.listCourses(approvalStatus, search));
    }

    @PostMapping("/courses/{id}/approve")
    public ResponseEntity<AdminCourseDto> approveCourse(
            @PathVariable Long id,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(adminPortalService.approveCourse(id, claims.userId(), reason));
    }

    @PostMapping("/courses/{id}/reject")
    public ResponseEntity<AdminCourseDto> rejectCourse(
            @PathVariable Long id,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(adminPortalService.rejectCourse(id, claims.userId(), reason));
    }

    @GetMapping("/course-revisions")
    public ResponseEntity<List<CourseRevisionDto>> listCourseRevisions(
            @RequestParam(required = false) String status
    ) {
        return ResponseEntity.ok(adminPortalService.listCourseRevisions(status));
    }

    @PostMapping("/course-revisions/{revisionId}/approve")
    public ResponseEntity<CourseRevisionDto> approveCourseRevision(
            @PathVariable Long revisionId,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        String notes = body != null ? body.reason() : null;
        return ResponseEntity.ok(adminPortalService.approveCourseRevision(revisionId, claims.userId(), notes));
    }

    @PostMapping("/course-revisions/{revisionId}/reject")
    public ResponseEntity<CourseRevisionDto> rejectCourseRevision(
            @PathVariable Long revisionId,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(adminPortalService.rejectCourseRevision(revisionId, claims.userId(), reason));
    }

    @GetMapping("/enrollments")
    public ResponseEntity<List<AdminEnrollmentDto>> listEnrollments(
            @RequestParam(required = false) String status
    ) {
        return ResponseEntity.ok(adminPortalService.listEnrollments(status));
    }

    @GetMapping("/payments")
    public ResponseEntity<List<PaymentHistoryDto>> listPayments(
            @RequestParam(required = false) String status
    ) {
        return ResponseEntity.ok(adminPortalService.listPayments(status));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<List<AdminAuditLogDto>> listAuditLogs(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String targetType,
            @RequestParam(defaultValue = "50") int limit
    ) {
        return ResponseEntity.ok(adminPortalService.listAuditLogs(action, targetType, limit));
    }
}
