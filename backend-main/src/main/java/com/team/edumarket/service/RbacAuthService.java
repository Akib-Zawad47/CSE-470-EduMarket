package com.team.edumarket.service;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.RbacUserRepository;
import com.team.edumarket.security.TokenService;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RbacAuthService {

    private static final Set<String> VALID_ROLES = Set.of("ADMIN", "INSTRUCTOR", "STUDENT", "AFFILIATE");

    private final RbacUserRepository rbacUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    public RbacAuthService(
            RbacUserRepository rbacUserRepository,
            PasswordEncoder passwordEncoder,
            TokenService tokenService
    ) {
        this.rbacUserRepository = rbacUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (request == null || isBlank(request.name()) || isBlank(request.email()) || isBlank(request.password())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name, email, and password are required.");
        }
        String role = (request.role() == null || request.role().isBlank())
                ? "STUDENT"
                : request.role().trim().toUpperCase(Locale.ROOT);

        if (!VALID_ROLES.contains(role)) {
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

        RbacUser saved = rbacUserRepository.save(user);
        createRoleSubtypeRecord(saved, request);

        String token = tokenService.generateToken(saved.getUserId(), saved.getEmail(), saved.getRole());
        return new AuthResponse(
                token,
                saved.getUserId(),
                saved.getName(),
                saved.getEmail(),
                saved.getRole(),
                workspacePathForRole(saved.getRole(), saved.getUserId()),
                permissionsForRole(saved.getRole())
        );
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        if (request == null || isBlank(request.email()) || isBlank(request.password())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email and password are required.");
        }

        RbacUser user = rbacUserRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password."));

        if (!matchesPassword(request.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        String token = tokenService.generateToken(user.getUserId(), user.getEmail(), user.getRole());
        return new AuthResponse(
                token,
                user.getUserId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                workspacePathForRole(user.getRole(), user.getUserId()),
                permissionsForRole(user.getRole())
        );
    }

    private boolean matchesPassword(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null || storedHash.isBlank()) {
            return false;
        }
        if (storedHash.startsWith("$2a$") || storedHash.startsWith("$2b$") || storedHash.startsWith("$2y$")) {
            return passwordEncoder.matches(rawPassword, storedHash);
        }
        return rawPassword.equals(storedHash);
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
                    "/workspace/admin/" + user.getUserId(),
                    List.of("Campaigns & Ad Spend", "Audience Segments", "Audit Logs", "Platform Governance"),
                    List.of("Isolated Student Checkout Data", "Unowned Private Threads")
            );
            case "INSTRUCTOR" -> new WorkspaceSummaryDTO(
                    user.getUserId(),
                    user.getName(),
                    "INSTRUCTOR",
                    "Instructor Studio Workspace",
                    "/workspace/instructor/" + user.getUserId(),
                    List.of("Own Courses & Landing Pages", "Instructor Portfolio", "Student Direct Messages"),
                    List.of("Admin Campaign Budgets", "Other Instructors' Private Data")
            );
            case "STUDENT" -> new WorkspaceSummaryDTO(
                    user.getUserId(),
                    user.getName(),
                    "STUDENT",
                    "Student Learning Workspace",
                    "/workspace/student/" + user.getUserId(),
                    List.of("Course Recommendations", "Advisor ChatBot", "Enrollments & Referrals", "Direct Messages"),
                    List.of("Admin Audit Logs", "Campaign Ad Spend Controls")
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
            case "ADMIN" -> rbacUserRepository.insertAdminSubtype(user.getUserId());
            case "AFFILIATE" -> {
                String code = !isBlank(request.referralCode())
                        ? request.referralCode().trim().toUpperCase(Locale.ROOT)
                        : "AFF-" + user.getUserId() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
                rbacUserRepository.insertAffiliateSubtype(user.getUserId(), code);
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported role");
        }
    }

    public String workspacePathForRole(String role, Long userId) {
        return switch (role.toUpperCase(Locale.ROOT)) {
            case "ADMIN" -> "/workspace/admin/" + userId;
            case "INSTRUCTOR" -> "/workspace/instructor/" + userId;
            case "STUDENT" -> "/workspace/student/" + userId;
            case "AFFILIATE" -> "/workspace/affiliate/" + userId;
            default -> "/";
        };
    }

    public List<String> permissionsForRole(String role) {
        return switch (role.toUpperCase(Locale.ROOT)) {
            case "ADMIN" -> List.of("workspace:admin", "campaigns:manage", "audit:read", "segments:manage");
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
