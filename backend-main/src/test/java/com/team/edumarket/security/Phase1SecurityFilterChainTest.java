package com.team.edumarket.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.team.edumarket.config.SecurityConfig;
import com.team.edumarket.controller.*;
import com.team.edumarket.dto.*;
import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.NotificationRepository;
import com.team.edumarket.repository.RbacUserRepository;
import com.team.edumarket.service.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

@WebMvcTest(controllers = {
        AuthAndWorkspaceController.class,
        StudentWishlistController.class,
        CheckoutController.class,
        InvoiceController.class,
        DirectMessageController.class,
        NotificationController.class,
        ReferralController.class,
        RewardController.class,
        RecommendationController.class,
        AffiliateController.class,
        PortfolioController.class,
        PaymentGatewayController.class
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
        "app.security.token-secret=test-only-256-bit-signing-key-for-edumarket-phase1-mvc-tests-0123456789",
        "app.security.rate-limit.enabled=false"
})
class Phase1SecurityFilterChainTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private RbacUserRepository rbacUserRepository;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private CheckoutService checkoutService;

    @MockitoBean
    private InvoiceService invoiceService;

    @MockitoBean
    private DirectMessagingService directMessagingService;

    @MockitoBean
    private BroadcastService broadcastService;

    @MockitoBean
    private AudienceService audienceService;

    @MockitoBean
    private SegmentService segmentService;

    @MockitoBean
    private NotificationLookupService notificationLookupService;

    @MockitoBean
    private NotificationRepository notificationRepository;

    @MockitoBean
    private ReferralService referralService;

    @MockitoBean
    private RewardService rewardService;

    @MockitoBean
    private RecommendationService recommendationService;

    @MockitoBean
    private AffiliateTrackingService affiliateTrackingService;

    @MockitoBean
    private PortfolioService portfolioService;

    private RbacUser adminUser;
    private RbacUser instructorUser;
    private RbacUser student4;
    private RbacUser student5;

    private String adminToken;
    private String instructorToken;
    private String student4Token;

    @BeforeEach
    void setUp() {
        String bcrypt = passwordEncoder.encode("StrongPass123!");
        adminUser = buildUser(1L, "Admin", "admin@edumarket.test", "ADMIN", bcrypt, 0);
        instructorUser = buildUser(2L, "Rahim", "rahim@edumarket.test", "INSTRUCTOR", bcrypt, 0);
        student4 = buildUser(4L, "Tanvir", "tanvir@edumarket.test", "STUDENT", bcrypt, 0);
        student5 = buildUser(5L, "Mim", "mim@edumarket.test", "STUDENT", bcrypt, 0);

        when(rbacUserRepository.findById(1L)).thenReturn(Optional.of(adminUser));
        when(rbacUserRepository.findById(2L)).thenReturn(Optional.of(instructorUser));
        when(rbacUserRepository.findById(4L)).thenReturn(Optional.of(student4));
        when(rbacUserRepository.findById(5L)).thenReturn(Optional.of(student5));

        adminToken = tokenService.generateToken(1L, adminUser.getEmail(), "ADMIN", 0);
        instructorToken = tokenService.generateToken(2L, instructorUser.getEmail(), "INSTRUCTOR", 0);
        student4Token = tokenService.generateToken(4L, student4.getEmail(), "STUDENT", 0);
    }

    @Test
    void legacyAccountTakeoverEndpointsAreBlocked() throws Exception {
        mockMvc.perform(post("/api/student-portal/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@edumarket.test\",\"password\":\"pwned1234\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/student-portal/login")
                        .header("Authorization", "Bearer " + student4Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@edumarket.test\",\"password\":\"hash_admin\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicAdminRegistrationIsDenied() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Evil\",\"email\":\"evil@edumarket.test\",\"password\":\"StrongPass123!\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void authenticationRejectsInvalidTokenAndRevokedAccount() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());

        // Valid active user passes
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(4));

        // Suspended account immediately loses token access
        student4.setAccountStatus("SUSPENDED");
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCannotPurchaseOrAccessStudentCommerce() throws Exception {
        mockMvc.perform(post("/api/v1/checkout/process")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseIds\":[1],\"paymentMethod\":\"Card\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/checkout/gateway/intent")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseIds\":[1],\"paymentMethod\":\"Card\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/wishlist/4")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/referrals/mine")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/rewards/balance")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/recommendations/student/4")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCannotAccessAdminOrInternalPaymentGatewayEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/checkout/students")
                        .header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/affiliates/attribute?clickId=1&enrollmentId=1")
                        .header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/payment-gateway/intents")
                        .header("Authorization", "Bearer " + student4Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/payment-gateway/authorize")
                        .header("Authorization", "Bearer " + student4Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"Card\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void crossUserIdorRequestsAreDenied() throws Exception {
        // Student 4 trying to read Student 5's wishlist, recommendations, inbox, messages, checkout, referrals, rewards
        mockMvc.perform(get("/api/wishlist/5").header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/recommendations/student/5").header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/notifications/inbox/5").header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/messages/threads?userId=5").header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/referrals/mine?studentId=5").header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/rewards/balance?studentId=5").header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/checkout/preview")
                        .header("Authorization", "Bearer " + student4Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentId\":5,\"courseIds\":[1]}"))
                .andExpect(status().isForbidden());

        // Instructor 2 trying to edit Instructor 3's portfolio
        mockMvc.perform(put("/api/public/instructors/3")
                        .header("Authorization", "Bearer " + instructorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijacked\",\"bio\":\"Owned\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void authenticatedPdfDownloadEnforcesOwnership() throws Exception {
        InvoiceSummaryDto inv4 = new InvoiceSummaryDto(
                10L, "INV-0010", 1L, 1L, 4L, "Tanvir", "tanvir@edumarket.test", "CSE", "UG",
                1L, "Web Dev", BigDecimal.valueOf(4500), BigDecimal.ZERO, null, null,
                "Card", "PAID", BigDecimal.valueOf(4500), LocalDate.now(), LocalDateTime.now()
        );
        InvoiceSummaryDto inv5 = new InvoiceSummaryDto(
                20L, "INV-0020", 2L, 2L, 5L, "Mim", "mim@edumarket.test", "EEE", "UG",
                1L, "Web Dev", BigDecimal.valueOf(4500), BigDecimal.ZERO, null, null,
                "Card", "PAID", BigDecimal.valueOf(4500), LocalDate.now(), LocalDateTime.now()
        );

        when(invoiceService.getInvoice(10L)).thenReturn(inv4);
        when(invoiceService.getInvoice(20L)).thenReturn(inv5);
        when(invoiceService.generateSingleInvoicePdf(10L)).thenReturn("%PDF-1.4 mock".getBytes());
        when(invoiceService.generateBatchInvoicePdf(eq(List.of(10L)), eq(4L))).thenReturn("%PDF-1.4 batch".getBytes());
        when(invoiceService.generateBatchInvoicePdf(eq(List.of(10L, 20L)), eq(4L)))
                .thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "Foreign invoice"));

        // Unauthenticated PDF download -> 401
        mockMvc.perform(get("/api/v1/invoices/10/pdf"))
                .andExpect(status().isUnauthorized());

        // Student 4 downloading Student 5's invoice PDF -> 403
        mockMvc.perform(get("/api/v1/invoices/20/pdf")
                        .header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isForbidden());

        // Student 4 downloading own invoice PDF -> 200 application/pdf
        mockMvc.perform(get("/api/v1/invoices/10/pdf")
                        .header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"INV-0010.pdf\""));

        // Student 4 downloading own batch receipt PDF -> 200 application/pdf
        mockMvc.perform(get("/api/v1/invoices/batch/pdf?ids=10")
                        .header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        // Student 4 including foreign invoice ID in batch -> 403
        mockMvc.perform(get("/api/v1/invoices/batch/pdf?ids=10,20")
                        .header("Authorization", "Bearer " + student4Token))
                .andExpect(status().isForbidden());
    }

    private RbacUser buildUser(Long id, String name, String email, String role, String hash, int tokenVersion) {
        RbacUser user = new RbacUser();
        user.setUserId(id);
        user.setName(name);
        user.setEmail(email);
        user.setRole(role);
        user.setPasswordHash(hash);
        user.setApprovalStatus("APPROVED");
        user.setAccountStatus("ACTIVE");
        user.setTokenVersion(tokenVersion);
        return user;
    }
}
