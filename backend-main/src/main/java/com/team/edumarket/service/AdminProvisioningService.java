package com.team.edumarket.service;

import com.team.edumarket.model.AdminAuditLog;
import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.AdminAuditLogRepository;
import com.team.edumarket.repository.RbacUserRepository;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Safe, idempotent environment-driven initial administrator provisioning.
 *
 * Guarantees:
 *  - Never hardcodes credentials in source code.
 *  - Never overwrites an existing administrator's password on restart.
 *  - Never promotes an existing non-admin account to ADMIN.
 *  - Ensures the provisioned admin is always APPROVED and ACTIVE with an admins subtype row.
 */
@Service
public class AdminProvisioningService {

    private static final Logger log = LoggerFactory.getLogger(AdminProvisioningService.class);
    private static final int MIN_PASSWORD_LENGTH = 8;

    public enum ProvisionResult {
        CREATED,
        ALREADY_EXISTS_PRESERVED,
        SKIPPED_NOT_CONFIGURED,
        SKIPPED_WEAK_PASSWORD,
        SKIPPED_ADMIN_ALREADY_PRESENT,
        REFUSED_NON_ADMIN_CONFLICT
    }

    private final RbacUserRepository rbacUserRepository;
    private final AdminAuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminProvisioningService(
            RbacUserRepository rbacUserRepository,
            AdminAuditLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.rbacUserRepository = rbacUserRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public ProvisionResult provisionInitialAdmin(String name, String email, String rawPassword, String phone) {
        if (isBlank(email) || isBlank(rawPassword)) {
            log.info("Initial admin provisioning skipped: set APP_ADMIN_INITIAL_EMAIL and APP_ADMIN_INITIAL_PASSWORD to provision the initial administrator.");
            return ProvisionResult.SKIPPED_NOT_CONFIGURED;
        }
        if (rawPassword.length() < MIN_PASSWORD_LENGTH) {
            log.warn("Initial admin provisioning skipped: APP_ADMIN_INITIAL_PASSWORD must be at least {} characters long.", MIN_PASSWORD_LENGTH);
            return ProvisionResult.SKIPPED_WEAK_PASSWORD;
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        Optional<RbacUser> existingByEmail = rbacUserRepository.findByEmailIgnoreCase(normalizedEmail);
        if (existingByEmail.isPresent()) {
            RbacUser existing = existingByEmail.get();
            if (!"ADMIN".equalsIgnoreCase(existing.getRole())) {
                log.error("Refusing to promote existing non-admin user '{}' (role={}) to ADMIN.",
                        normalizedEmail, existing.getRole());
                return ProvisionResult.REFUSED_NON_ADMIN_CONFLICT;
            }
            // Never overwrite existing admin password! Ensure subtype & approved/active state are intact.
            rbacUserRepository.insertAdminSubtype(existing.getUserId());
            if (!existing.isAccessAllowed()) {
                existing.setApprovalStatus("APPROVED");
                existing.setAccountStatus("ACTIVE");
                existing.setDeletedAt(null);
                rbacUserRepository.save(existing);
            }
            log.info("Initial administrator '{}' already exists; existing password hash preserved.", normalizedEmail);
            return ProvisionResult.ALREADY_EXISTS_PRESERVED;
        }

        if (rbacUserRepository.existsByRoleIgnoreCase("ADMIN")) {
            log.info("An administrator account already exists; skipping initial admin creation for '{}'.", normalizedEmail);
            return ProvisionResult.SKIPPED_ADMIN_ALREADY_PRESENT;
        }

        RbacUser admin = new RbacUser();
        admin.setName(isBlank(name) ? "System Administrator" : name.trim());
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(passwordEncoder.encode(rawPassword));
        admin.setPhone(isBlank(phone) ? null : phone.trim());
        admin.setRole("ADMIN");
        admin.setApprovalStatus("APPROVED");
        admin.setAccountStatus("ACTIVE");
        admin.setTokenVersion(0);
        admin.setApprovedAt(LocalDateTime.now());

        RbacUser saved = rbacUserRepository.save(admin);
        rbacUserRepository.insertAdminSubtype(saved.getUserId());

        AdminAuditLog audit = new AdminAuditLog();
        audit.setAdminUserId(saved.getUserId());
        audit.setAction("ADMIN_PROVISIONED");
        audit.setTargetType("USER");
        audit.setTargetId(saved.getUserId());
        audit.setPreviousState("NONE");
        audit.setNewState("ADMIN:APPROVED:ACTIVE");
        audit.setReason("Initial administrator provisioned via environment configuration.");
        auditLogRepository.save(audit);

        log.info("Initial administrator provisioned successfully for '{}'.", normalizedEmail);
        return ProvisionResult.CREATED;
    }

    private boolean isBlank(String val) {
        return val == null || val.trim().isEmpty();
    }
}
