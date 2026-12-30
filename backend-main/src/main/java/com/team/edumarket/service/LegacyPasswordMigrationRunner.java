package com.team.edumarket.service;

import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.RbacUserRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opt-in, non-destructive migration helper that upgrades legacy non-BCrypt password_hash values
 * to BCrypt hashes when APP_AUTH_MIGRATE_LEGACY_HASHES=true is explicitly enabled.
 */
@Component
@ConditionalOnProperty(name = "app.auth.migrate-legacy-hashes", havingValue = "true")
public class LegacyPasswordMigrationRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LegacyPasswordMigrationRunner.class);

    private final RbacUserRepository rbacUserRepository;
    private final PasswordEncoder passwordEncoder;

    public LegacyPasswordMigrationRunner(RbacUserRepository rbacUserRepository, PasswordEncoder passwordEncoder) {
        this.rbacUserRepository = rbacUserRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<RbacUser> users = rbacUserRepository.findAll();
        int upgraded = 0;
        for (RbacUser user : users) {
            String stored = user.getPasswordHash();
            if (stored != null && !stored.isBlank() && !RbacAuthService.isBcryptHash(stored)) {
                user.setPasswordHash(passwordEncoder.encode(stored));
                user.setTokenVersion(user.getTokenVersion() + 1);
                rbacUserRepository.save(user);
                upgraded++;
            }
        }
        log.info("Legacy password hash migration complete: upgraded {} account(s) to BCrypt.", upgraded);
    }
}
