package com.team.edumarket.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.team.edumarket.config.SecurityConfig;
import com.team.edumarket.controller.AdminRefundController;
import com.team.edumarket.controller.ChatbotController;
import com.team.edumarket.controller.CompetitorBenchmarkController;
import com.team.edumarket.controller.GlobalExceptionHandler;
import com.team.edumarket.dto.ChatResponse;
import com.team.edumarket.dto.RefundResponseDto;
import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.RbacUserRepository;
import com.team.edumarket.service.AdminRefundService;
import com.team.edumarket.service.ChatbotService;
import com.team.edumarket.service.CompetitorBenchmarkService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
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
        ChatbotController.class,
        CompetitorBenchmarkController.class,
        AdminRefundController.class
})
@Import({
        GlobalExceptionHandler.class,
        SecurityConfig.class,
        TokenService.class,
        BearerTokenAuthenticationFilter.class,
        RateLimitingFilter.class,
        WorkspaceAccessInterceptor.class
})
@TestPropertySource(properties = {
        "app.security.token-secret=test-only-256-bit-signing-key-for-edumarket-phase5-hardening-tests-0123456789",
        "app.security.rate-limit.enabled=false"
})
class Phase5HardeningMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private TokenService tokenService;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private RbacUserRepository rbacUserRepository;
    @MockitoBean private ChatbotService chatbotService;
    @MockitoBean private CompetitorBenchmarkService benchmarkService;
    @MockitoBean private AdminRefundService adminRefundService;

    private String adminToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        String bcrypt = passwordEncoder.encode("StrongPass123!");
        RbacUser admin = buildUser(1L, "Admin", "admin@edumarket.test", "ADMIN", bcrypt);
        RbacUser student = buildUser(4L, "Tanvir", "tanvir@edumarket.test", "STUDENT", bcrypt);

        when(rbacUserRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(rbacUserRepository.findById(4L)).thenReturn(Optional.of(student));

        adminToken = tokenService.generateToken(1L, admin.getEmail(), "ADMIN", 0);
        studentToken = tokenService.generateToken(4L, student.getEmail(), "STUDENT", 0);
    }

    @Test
    void globalExceptionHandlerReturns404ForMissingEntityAnd400ForBadPathType() throws Exception {
        when(benchmarkService.getBenchmarkForCourse(eq(999L), eq(null)))
                .thenThrow(new IllegalArgumentException("Course not found"));

        // Missing entity -> 404 NOT_FOUND
        mockMvc.perform(get("/api/benchmarks/course/999")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // Non-numeric path variable -> 400 BAD_REQUEST
        mockMvc.perform(get("/api/benchmarks/course/not-a-number")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void chatbotReturnsCreatedSessionIdAndAdminRefundRequiresAdminRole() throws Exception {
        when(chatbotService.processMessage(any(), eq(null), eq("Hello EduBot")))
                .thenReturn(new ChatResponse(42L, "Welcome to EduMarket!"));

        mockMvc.perform(post("/api/chatbot/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hello EduBot\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value(42))
                .andExpect(jsonPath("$.response").value("Welcome to EduMarket!"));

        // Refund endpoint blocked for STUDENT -> 403
        mockMvc.perform(post("/api/admin/payments/50/refund")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"test\"}"))
                .andExpect(status().isForbidden());

        // Refund endpoint allowed for ADMIN -> 200
        when(adminRefundService.processRefund(50L, 1L, "Duplicate charge")).thenReturn(
                new RefundResponseDto(99L, 50L, 60L, 4L, new BigDecimal("4000.00"), 20, 1,
                        "PROCESSED", "Duplicate charge", 1L, LocalDateTime.now())
        );
        mockMvc.perform(post("/api/admin/payments/50/refund")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Duplicate charge\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.restoredRewardPoints").value(20));
    }

    private RbacUser buildUser(Long id, String name, String email, String role, String hash) {
        RbacUser u = new RbacUser();
        u.setUserId(id);
        u.setName(name);
        u.setEmail(email);
        u.setRole(role);
        u.setApprovalStatus("APPROVED");
        u.setAccountStatus("ACTIVE");
        u.setPasswordHash(hash);
        u.setTokenVersion(0);
        return u;
    }
}
