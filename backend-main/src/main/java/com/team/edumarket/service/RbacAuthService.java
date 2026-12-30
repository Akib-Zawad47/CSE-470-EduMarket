package com.team.edumarket.service;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.RbacUserRepository;
import com.team.edumarket.security.TokenService;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RbacAuthService {

    private static final Set<String> PUBLIC_REGISTRATION_ROLES = Set.of("INSTRUCTOR", "STUDENT", "AFFILIATE");
    private static final int MIN_PASSWORD_LENGTH = 8;

    private final RbacUserRepository rbacUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final boolean requireApprovalOnRegister;
    private final LeadScoringService leadScoringService;

    @Autowired
    public RbacAuthService(
            RbacUserRepository rbacUserRepository,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            @Value("${app.auth.require-approval-on-register:true}") boolean requireApprovalOnRegister,
            @Autowired(required = false) LeadScoringService leadScoringService
    ) {
        this.rbacUserRepository = rbacUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.requireApprovalOnRegister = requireApprovalOnRegister;
        this.leadScoringService = leadScoringService;
    }

    public RbacAuthService(
            RbacUserRepository rbacUserRepository,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            boolean requireApprovalOnRegister
    ) {
        this(rbacUserRepository, passwordEncoder, tokenService, requireApprovalOnRegister, null);
    }

    public RbacAuthService(
            RbacUserRepository rbacUserRepository,
            PasswordEncoder passwordEncoder,
            TokenService tokenService
    ) {
        this(rbacUserRepository, passwordEncoder, tokenService, true, null);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (request == null || isBlank(request.name()) || isBlank(request.email()) || isBlank(request.password())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name, email, and password are required.");
        }
        if (request.password().length() < MIN_PASSWORD_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password must be at least " + MIN_PASSWORD_LENGTH + " characters long."
            );
        }

        String role = (request.role() == null || request.role().isBlank())
                ? "STUDENT"
                : request.role().trim().toUpperCase(Locale.ROOT);

        if ("ADMIN".equals(role)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Admin accounts cannot be created through public registration."
            );
        }
        if (!PUBLIC_REGISTRATION_ROLES.contains(role)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid role: " + role);
        }

        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (rbacUserRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered.");
        }

        RbacUser user = new RbacUser();
        user.setName(request.name().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setPhone(request.phone() != null && !request.phone().isBlank() ? request.phone().trim() : null);
        user.setRole(role);
        user.setApprovalStatus(requireApprovalOnRegister ? "PENDING" : "APPROVED");
        user.setAccountStatus("ACTIVE");
        user.setTokenVersion(0);

        RbacUser saved = rbacUserRepository.save(user);
        createRoleSubtypeRecord(saved, request);

        if ("STUDENT".equalsIgnoreCase(saved.getRole()) && leadScoringService != null) {
            try {
                leadScoringService.ensureLeadForStudent(saved.getName(), saved.getEmail(), saved.getPhone(), null);
            } catch (Exception ignored) {
                // Automatic lead creation must never block student registration
            }
        }

        boolean accessAllowed = saved.isAccessAllowed();
        String token = accessAllowed
                ? tokenService.generateToken(saved.getUserId(), saved.getEmail(), saved.getRole(), saved.getTokenVersion())
                : null;
        String statusMessage = accessAllowed
                ? "Registration successful."
                : "Registration submitted. Your " + role.toLowerCase(Locale.ROOT)
                        + " application is pending administrator approval.";

        return new AuthResponse(
                token,
                saved.getUserId(),
                saved.getName(),
                saved.getEmail(),
                saved.getRole(),
                workspacePathForRole(saved.getRole(), saved.getUserId()),
                permissionsForRole(saved.getRole()),
                saved.getApprovalStatus(),
                saved.getAccountStatus(),
                statusMessage
        );
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        RbacUser user = verifyCredentialsAndEligibility(request);
        return buildAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse adminLogin(LoginRequest request) {
        RbacUser user = verifyCredentialsAndEligibility(request);
        if (!"ADMIN".equalsIgnoreCase(user.getRole())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrator privileges are required to sign in to the Admin Portal."
            );
        }
        return buildAuthResponse(user);
    }

    private RbacUser verifyCredentialsAndEligibility(LoginRequest request) {
        if (request == null || isBlank(request.email()) || isBlank(request.password())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email and password are required.");
        }

        RbacUser user = rbacUserRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password."));

        if (!isBcryptHash(user.getPasswordHash())) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Account password requires BCrypt migration or reset before login."
            );
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        enforceAccountEligibility(user);
        return user;
    }

    private AuthResponse buildAuthResponse(RbacUser user) {
        String token = tokenService.generateToken(
                user.getUserId(),
                user.getEmail(),
                user.getRole(),
                user.getTokenVersion()
        );
        return new AuthResponse(
                token,
                user.getUserId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                workspacePathForRole(user.getRole(), user.getUserId()),
                permissionsForRole(user.getRole()),
                user.getApprovalStatus(),
                user.getAccountStatus(),
                "Signed in successfully."
        );
    }

    @Transactional
    public void logout(Long userId) {
        if (userId != null) {
            rbacUserRepository.incrementTokenVersion(userId);
        }
    }

    @Transactional
    public void revokeUserTokens(Long userId) {
        if (userId != null) {
            rbacUserRepository.incrementTokenVersion(userId);
        }
    }

    private void enforceAccountEligibility(RbacUser user) {
        if (user.getDeletedAt() != null || "DEACTIVATED".equalsIgnoreCase(user.getAccountStatus())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account has been deactivated.");
        }
        if ("SUSPENDED".equalsIgnoreCase(user.getAccountStatus())) {
            String reason = !isBlank(user.getStatusReason()) ? " Reason: " + user.getStatusReason().trim() : "";
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Account is suspended. Contact an administrator." + reason
            );
        }
        if ("PENDING".equalsIgnoreCase(user.getApprovalStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Your account application is still pending administrator approval."
            );
        }
        if ("REJECTED".equalsIgnoreCase(user.getApprovalStatus())) {
            String reason = !isBlank(user.getRejectionReason()) ? " Reason: " + user.getRejectionReason().trim() : "";
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Your account application was rejected." + reason
            );
        }
        if (!user.isAccessAllowed()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is not eligible to sign in.");
        }
    }

    public static boolean isBcryptHash(String storedHash) {
        return storedHash != null
                && (storedHash.startsWith("$2a$") || storedHash.startsWith("$2b$") || storedHash.startsWith("$2y$"));
    }

    @Transactional(readOnly = true)
    public UserProfileDTO getProfile(Long userId) {
        RbacUser user = rbacUserRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
        return new UserProfileDTO(
                user.getUserId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                workspacePathForRole(user.getRole(), user.getUserId()),
                permissionsForRole(user.getRole()),
                user.getCreatedAt()
        );
    }

    public WorkspaceSummaryDTO getWorkspaceSummary(Long userId, String role) {
        RbacUser user = rbacUserRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));

        return switch (role.toUpperCase(Locale.ROOT)) {
            case "ADMIN" -> new WorkspaceSummaryDTO(
                    user.getUserId(),
                    user.getName(),
                    "ADMIN",
                    "System Admin Workspace",
                    "/admin",
                    List.of("Admin Portal & Approvals", "User & Course Governance", "Payments & Enrollment Monitoring", "Audit Logs"),
                    List.of("Student Checkout & Purchasing", "Unowned Private Threads")
            );
            case "INSTRUCTOR" -> new WorkspaceSummaryDTO(
                    user.getUserId(),
                    user.getName(),
                    "INSTRUCTOR",
                    "Instructor Studio Workspace",
                    "/workspace/instructor/" + user.getUserId(),
                    List.of("Own Courses & Landing Pages", "Instructor Portfolio", "Student Direct Messages"),
                    List.of("Admin Portal & Governance", "Other Instructors' Private Data")
            );
            case "STUDENT" -> new WorkspaceSummaryDTO(
                    user.getUserId(),
                    user.getName(),
                    "STUDENT",
                    "Student Learning Workspace",
                    "/workspace/student/" + user.getUserId(),
                    List.of("Course Recommendations", "Advisor ChatBot", "Enrollments & Referrals", "Direct Messages"),
                    List.of("Admin Portal & Audit Logs", "Campaign Ad Spend Controls")
            );
            case "AFFILIATE" -> new WorkspaceSummaryDTO(
                    user.getUserId(),
                    user.getName(),
                    "AFFILIATE",
                    "Affiliate Partner Workspace",
                    "/workspace/affiliate/" + user.getUserId(),
                    List.of("Referral & Tracking Links", "Click Attribution", "Commission Overview"),
                    List.of("System Admin Console", "Student/Instructor Private Workspaces")
            );
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Unsupported role: " + role);
        };
    }

    private void createRoleSubtypeRecord(RbacUser user, RegisterRequest request) {
        switch (user.getRole()) {
            case "STUDENT" -> rbacUserRepository.insertStudentSubtype(
                    user.getUserId(),
                    isBlank(request.major()) ? "General Studies" : request.major().trim(),
                    isBlank(request.level()) ? "Beginner" : request.level().trim()
            );
            case "INSTRUCTOR" -> rbacUserRepository.insertInstructorSubtype(
                    user.getUserId(),
                    isBlank(request.bio()) ? "Course Instructor on EduMarket" : request.bio().trim()
            );
            case "AFFILIATE" -> {
                String code = !isBlank(request.referralCode())
                        ? request.referralCode().trim().toUpperCase(Locale.ROOT)
                        : "AFF-" + user.getUserId() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
                rbacUserRepository.insertAffiliateSubtype(user.getUserId(), code);
            }
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Unsupported public registration role.");
        }
    }

    public String workspacePathForRole(String role, Long userId) {
        return switch (role.toUpperCase(Locale.ROOT)) {
            case "ADMIN" -> "/admin";
            case "INSTRUCTOR" -> "/workspace/instructor/" + userId;
            case "STUDENT" -> "/workspace/student/" + userId;
            case "AFFILIATE" -> "/workspace/affiliate/" + userId;
            default -> "/";
        };
    }

    public List<String> permissionsForRole(String role) {
        return switch (role.toUpperCase(Locale.ROOT)) {
            case "ADMIN" -> List.of("admin:portal", "users:manage", "courses:approve", "audit:read", "campaigns:manage", "segments:manage");
            case "INSTRUCTOR" -> List.of("workspace:instructor", "courses:manage", "messages:thread");
            case "STUDENT" -> List.of("workspace:student", "recommendations:read", "enrollments:manage", "messages:thread");
            case "AFFILIATE" -> List.of("workspace:affiliate", "referrals:track", "commissions:read");
            default -> List.of();
        };
    }

    private boolean isBlank(String val) {
        return val == null || val.trim().isEmpty();
    }
}
