package com.team.edumarket.security;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.team.edumarket.config.SecurityConfig;
import com.team.edumarket.controller.AdminController;
import com.team.edumarket.controller.AuthAndWorkspaceController;
import com.team.edumarket.dto.AdminDashboardDto;
import com.team.edumarket.dto.AdminUserDto;
import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.RbacUserRepository;
import com.team.edumarket.service.AdminPortalService;
import com.team.edumarket.service.RbacAuthService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {
        AuthAndWorkspaceController.class,
        AdminController.class
})
@Import({
        SecurityConfig.class,
        TokenService.class,
        BearerTokenAuthenticationFilter.class,
        RateLimitingFilter.class,
        WorkspaceAccessInterceptor.class,
        RbacAuthService.class
})
@TestPropertySource(properties = {
        "app.security.token-secret=test-only-256-bit-signing-key-for-edumarket-phase2-admin-tests-0123456789",
        "app.security.rate-limit.enabled=false",
        "app.auth.require-approval-on-register=true"
})
class Phase2AdminSecurityMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private TokenService tokenService;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private RbacUserRepository rbacUserRepository;
    @MockitoBean private AdminPortalService adminPortalService;

    private RbacUser adminUser;
    private RbacUser studentUser;
    private RbacUser instructorUser;
    private RbacUser pendingUser;

    private String adminToken;
    private String studentToken;
    private String instructorToken;

    @BeforeEach
    void setUp() {
        String bcrypt = passwordEncoder.encode("AdminPass123!");
        adminUser = buildUser(1L, "Root Admin", "admin@edumarket.test", "ADMIN", "APPROVED", "ACTIVE", bcrypt);
        studentUser = buildUser(4L, "Tanvir", "tanvir@edumarket.test", "STUDENT", "APPROVED", "ACTIVE", bcrypt);
        instructorUser = buildUser(2L, "Rahim", "rahim@edumarket.test", "INSTRUCTOR", "APPROVED", "ACTIVE", bcrypt);
        pendingUser = buildUser(9L, "Pending", "pending@edumarket.test", "STUDENT", "PENDING", "ACTIVE", bcrypt);

        when(rbacUserRepository.findById(1L)).thenReturn(Optional.of(adminUser));
        when(rbacUserRepository.findById(4L)).thenReturn(Optional.of(studentUser));
        when(rbacUserRepository.findById(2L)).thenReturn(Optional.of(instructorUser));
        when(rbacUserRepository.findById(9L)).thenReturn(Optional.of(pendingUser));

        when(rbacUserRepository.findByEmailIgnoreCase("admin@edumarket.test")).thenReturn(Optional.of(adminUser));
        when(rbacUserRepository.findByEmailIgnoreCase("tanvir@edumarket.test")).thenReturn(Optional.of(studentUser));
        when(rbacUserRepository.findByEmailIgnoreCase("pending@edumarket.test")).thenReturn(Optional.of(pendingUser));

        adminToken = tokenService.generateToken(1L, adminUser.getEmail(), "ADMIN", 0);
        studentToken = tokenService.generateToken(4L, studentUser.getEmail(), "STUDENT", 0);
        instructorToken = tokenService.generateToken(2L, instructorUser.getEmail(), "INSTRUCTOR", 0);
    }

    @Test
    void adminLoginSucceedsForAdminAndRejectsInvalidOrNonAdmin() throws Exception {
        // Valid admin login
        mockMvc.perform(post("/api/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@edumarket.test\",\"password\":\"AdminPass123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.workspacePath").value("/admin"));

        // Invalid admin password -> 401
        mockMvc.perform(post("/api/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@edumarket.test\",\"password\":\"WrongPassword!\"}"))
                .andExpect(status().isUnauthorized());

        // Ordinary student attempting admin login -> 403
        mockMvc.perform(post("/api/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"tanvir@edumarket.test\",\"password\":\"AdminPass123!\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void pendingUserCannotLoginOrAccessProtectedEndpoints() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"pending@edumarket.test\",\"password\":\"AdminPass123!\"}"))
                .andExpect(status().isForbidden());

        String pendingToken = tokenService.generateToken(9L, pendingUser.getEmail(), "STUDENT", 0);
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + pendingToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminEndpointsRejectUnauthorizedRolesAndAllowAdmin() throws Exception {
        AdminDashboardDto summary = new AdminDashboardDto(
                10, 5, 2, 2, 1, 2, 1, 1, 0, 8, 0, 9, 1, 0,
                4, 1, 3, 0, 6, 3, 1, 1, 1, 6, 4, 0, 1, 1, new BigDecimal("16200.00"), List.of()
        );
        when(adminPortalService.getDashboardSummary()).thenReturn(summary);
        when(adminPortalService.approveUser(eq(9L), eq(1L), any())).thenReturn(
                new AdminUserDto(9L, "Pending", "pending@edumarket.test", null, "STUDENT",
                        "APPROVED", "ACTIVE", 1L, "Root Admin", null, null, null, null, null, null, null,
                        null, null, null, null, null, null, null, 0, 0)
        );
        when(adminPortalService.listAuditLogs(any(), any(), anyInt())).thenReturn(List.of());

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());

        // Student -> 403
        mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users/9/approve").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // Instructor -> 403
        mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + instructorToken))
                .andExpect(status().isForbidden());

        // Admin -> 200
        mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(10))
                .andExpect(jsonPath("$.pendingApplications").value(2));

        mockMvc.perform(post("/api/admin/users/9/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Verified\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"));

        mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void tokenInvalidatedImmediatelyAfterSuspension() throws Exception {
        // Before suspension -> 200
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk());

        // Simulate admin suspending student & bumping tokenVersion
        studentUser.setAccountStatus("SUSPENDED");
        studentUser.setTokenVersion(1);

        // Old token immediately rejected -> 401
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isUnauthorized());
    }

    private RbacUser buildUser(Long id, String name, String email, String role,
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
