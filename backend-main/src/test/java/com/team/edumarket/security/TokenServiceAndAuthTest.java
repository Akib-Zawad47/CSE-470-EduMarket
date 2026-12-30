package com.team.edumarket.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.team.edumarket.dto.AuthResponse;
import com.team.edumarket.dto.LoginRequest;
import com.team.edumarket.dto.RegisterRequest;
import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.RbacUserRepository;
import com.team.edumarket.service.RbacAuthService;
import jakarta.servlet.FilterChain;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class TokenServiceAndAuthTest {

    private static final String TEST_SECRET = "test-only-256-bit-signing-key-for-edumarket-phase1-tests-0123456789";

    @Mock
    private RbacUserRepository rbacUserRepository;

    private PasswordEncoder passwordEncoder;
    private TokenService tokenService;
    private RbacAuthService rbacAuthService;
    private BearerTokenAuthenticationFilter authFilter;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        tokenService = new TokenService(TEST_SECRET, 3600);
        rbacAuthService = new RbacAuthService(rbacUserRepository, passwordEncoder, tokenService, false);
        authFilter = new BearerTokenAuthenticationFilter(tokenService, rbacUserRepository);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void tokenServiceRejectsWeakAndPlaceholderSecrets() {
        assertThrows(IllegalStateException.class,
                () -> new TokenService("change-me-in-production-edumarket-secret-key", 3600));
        assertThrows(IllegalStateException.class,
                () -> new TokenService("short-secret", 3600));
        assertThrows(IllegalStateException.class,
                () -> new TokenService("", 3600));
    }

    @Test
    void tokenServiceGeneratesAndValidatesStandardJwtAndRejectsTampering() {
        String token = tokenService.generateToken(4L, "tanvir@edumarket.test", "STUDENT", 2);
        String[] parts = token.split("\\.");
        assertEquals(3, parts.length, "JWT must have 3 dot-separated parts");

        TokenService.TokenClaims claims = tokenService.parseAndValidate(token);
        assertNotNull(claims);
        assertEquals(4L, claims.userId());
        assertEquals("tanvir@edumarket.test", claims.email());
        assertEquals("STUDENT", claims.role());
        assertEquals(2, claims.tokenVersion());

        // Tamper payload
        String tamperedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"uid\":1,\"sub\":\"admin@edumarket.test\",\"role\":\"ADMIN\",\"ver\":0,\"exp\":9999999999}".getBytes());
        assertNull(tokenService.parseAndValidate(parts[0] + "." + tamperedPayload + "." + parts[2]));

        // Reject alg:none header
        String noneHeader = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes());
        assertNull(tokenService.parseAndValidate(noneHeader + "." + parts[1] + "."));

        // Reject token signed with a different key
        TokenService otherService = new TokenService("another-completely-different-256-bit-key-value-9876543210", 3600);
        assertNull(otherService.parseAndValidate(token));
    }

    @Test
    void publicAdminRegistrationIsRejectedWithForbidden() {
        RegisterRequest req = new RegisterRequest(
                "Fake Admin", "fakeadmin@edumarket.test", "StrongPass123!", "01700000099", "ADMIN", null, null, null, null
        );
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> rbacAuthService.register(req));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(rbacUserRepository, never()).save(any());
    }

    @Test
    void validStudentRegistrationUsesBcryptAndIssuesToken() {
        when(rbacUserRepository.existsByEmailIgnoreCase("newstudent@edumarket.test")).thenReturn(false);
        when(rbacUserRepository.save(any(RbacUser.class))).thenAnswer(inv -> {
            RbacUser u = inv.getArgument(0);
            u.setUserId(42L);
            return u;
        });

        RegisterRequest req = new RegisterRequest(
                "New Student", "NewStudent@edumarket.test", "SecurePass123!", null, "STUDENT", "CSE", "Undergraduate", null, null
        );
        AuthResponse res = rbacAuthService.register(req);

        assertNotNull(res.token());
        assertEquals("STUDENT", res.role());
        assertEquals(42L, res.userId());
        verify(rbacUserRepository).save(argThat(u -> RbacAuthService.isBcryptHash(u.getPasswordHash())
                && !u.getPasswordHash().equals("SecurePass123!")));
        verify(rbacUserRepository).insertStudentSubtype(42L, "CSE", "Undergraduate");
    }

    @Test
    void loginRejectsPlaintextLegacyPasswordHashWithoutFallback() {
        RbacUser legacyUser = activeUser(4L, "tanvir@edumarket.test", "STUDENT", "hash_stu1", 0);
        when(rbacUserRepository.findByEmailIgnoreCase("tanvir@edumarket.test")).thenReturn(Optional.of(legacyUser));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> rbacAuthService.login(new LoginRequest("tanvir@edumarket.test", "hash_stu1")));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
    }

    @Test
    void loginRejectsSuspendedDeactivatedAndPendingUsers() {
        String bcrypt = passwordEncoder.encode("ValidPass123!");

        RbacUser suspended = activeUser(5L, "sus@edumarket.test", "STUDENT", bcrypt, 0);
        suspended.setAccountStatus("SUSPENDED");
        when(rbacUserRepository.findByEmailIgnoreCase("sus@edumarket.test")).thenReturn(Optional.of(suspended));
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> rbacAuthService.login(new LoginRequest("sus@edumarket.test", "ValidPass123!"))).getStatusCode());

        RbacUser deactivated = activeUser(6L, "deact@edumarket.test", "STUDENT", bcrypt, 0);
        deactivated.setAccountStatus("DEACTIVATED");
        when(rbacUserRepository.findByEmailIgnoreCase("deact@edumarket.test")).thenReturn(Optional.of(deactivated));
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> rbacAuthService.login(new LoginRequest("deact@edumarket.test", "ValidPass123!"))).getStatusCode());

        RbacUser pending = activeUser(7L, "pend@edumarket.test", "INSTRUCTOR", bcrypt, 0);
        pending.setApprovalStatus("PENDING");
        when(rbacUserRepository.findByEmailIgnoreCase("pend@edumarket.test")).thenReturn(Optional.of(pending));
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> rbacAuthService.login(new LoginRequest("pend@edumarket.test", "ValidPass123!"))).getStatusCode());
    }

    @Test
    void bearerFilterInvalidatesTokensAfterStatusChangeOrTokenVersionBump() throws Exception {
        String bcrypt = passwordEncoder.encode("ValidPass123!");
        RbacUser user = activeUser(4L, "tanvir@edumarket.test", "STUDENT", bcrypt, 1);
        String tokenV1 = tokenService.generateToken(4L, "tanvir@edumarket.test", "STUDENT", 1);

        // 1. Valid active user with matching token_version -> authenticated
        when(rbacUserRepository.findById(4L)).thenReturn(Optional.of(user));
        runFilterWithToken(tokenV1);
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());

        // 2. After logout/revocation (token_version incremented to 2) -> rejected
        SecurityContextHolder.clearContext();
        user.setTokenVersion(2);
        runFilterWithToken(tokenV1);
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        // 3. After suspension -> rejected even with matching token_version
        SecurityContextHolder.clearContext();
        user.setTokenVersion(1);
        user.setAccountStatus("SUSPENDED");
        runFilterWithToken(tokenV1);
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        // 4. After soft-delete -> rejected
        SecurityContextHolder.clearContext();
        user.setAccountStatus("ACTIVE");
        user.setDeletedAt(LocalDateTime.now());
        runFilterWithToken(tokenV1);
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        // 5. Pending approval -> rejected
        SecurityContextHolder.clearContext();
        user.setDeletedAt(null);
        user.setApprovalStatus("PENDING");
        runFilterWithToken(tokenV1);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void rateLimitingFilterBlocksExcessiveRequestsWith429() throws Exception {
        RateLimitingFilter limiter = new RateLimitingFilter(true, 2, 2, 2, 2);
        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("10.0.0.5");
            MockHttpServletResponse res = new MockHttpServletResponse();
            limiter.doFilter(req, res, chain);
            assertEquals(200, res.getStatus());
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr("10.0.0.5");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        limiter.doFilter(blockedReq, blockedRes, chain);
        assertEquals(429, blockedRes.getStatus());
        assertNotNull(blockedRes.getHeader("Retry-After"));
    }

    private void runFilterWithToken(String token) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/auth/me");
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        authFilter.doFilter(req, res, chain);
    }

    private RbacUser activeUser(Long id, String email, String role, String hash, int tokenVersion) {
        RbacUser user = new RbacUser();
        user.setUserId(id);
        user.setName("Test User");
        user.setEmail(email);
        user.setRole(role);
        user.setPasswordHash(hash);
        user.setApprovalStatus("APPROVED");
        user.setAccountStatus("ACTIVE");
        user.setTokenVersion(tokenVersion);
        return user;
    }
}
