package com.team.edumarket.security;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.team.edumarket.config.SecurityConfig;
import com.team.edumarket.controller.CheckoutController;
import com.team.edumarket.dto.CheckoutResponse;
import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.RbacUserRepository;
import com.team.edumarket.service.CheckoutService;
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

@WebMvcTest(controllers = {CheckoutController.class})
@Import({
        SecurityConfig.class,
        TokenService.class,
        BearerTokenAuthenticationFilter.class,
        RateLimitingFilter.class,
        WorkspaceAccessInterceptor.class
})
@TestPropertySource(properties = {
        "app.security.token-secret=test-only-256-bit-signing-key-for-edumarket-phase4-payment-tests-0123456789",
        "app.security.rate-limit.enabled=false"
})
class Phase4PaymentMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private TokenService tokenService;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private RbacUserRepository rbacUserRepository;
    @MockitoBean private CheckoutService checkoutService;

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
    void sslCommerzIpnEndpointIsPublicForGatewayCallbacksWhileVerifyEndpointRequiresStudentRole() throws Exception {
        CheckoutResponse verified = new CheckoutResponse(
                true, "PAID", "SSL-ABC123", "Verified", "SSLCommerz (BKASH)",
                new BigDecimal("250.00"), BigDecimal.ZERO, 0, BigDecimal.ZERO,
                new BigDecimal("250.00"), 0, List.of(), List.of(),
                "SSLCommerz Hosted Redirect", "SSL-ABC123"
        );
        when(checkoutService.handleSslCommerzIpn(eq("SSL-ABC123"), eq("VAL_99"), eq("VALID")))
                .thenReturn(verified);
        when(checkoutService.verifySslCommerzPayment(eq(4L), eq("SSL-ABC123"), eq("VAL_99")))
                .thenReturn(verified);

        // Server-to-server SSLCommerz IPN callback works without student JWT (auth is Order Validation API)
        mockMvc.perform(post("/api/v1/checkout/sslcommerz/ipn")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("tran_id", "SSL-ABC123")
                        .param("val_id", "VAL_99")
                        .param("status", "VALID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.transactionRef").value("SSL-ABC123"));

        // Student return-URL verify endpoint requires ROLE_STUDENT
        mockMvc.perform(post("/api/v1/checkout/sslcommerz/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tranId\":\"SSL-ABC123\",\"valId\":\"VAL_99\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/checkout/sslcommerz/verify")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tranId\":\"SSL-ABC123\",\"valId\":\"VAL_99\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/checkout/sslcommerz/verify")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tranId\":\"SSL-ABC123\",\"valId\":\"VAL_99\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));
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
