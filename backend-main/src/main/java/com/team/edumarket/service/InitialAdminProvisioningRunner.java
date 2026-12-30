package com.team.edumarket.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Runs idempotent initial administrator provisioning on application startup using environment variables.
 */
@Component
public class InitialAdminProvisioningRunner implements ApplicationRunner {

    private final AdminProvisioningService provisioningService;
    private final String initialName;
    private final String initialEmail;
    private final String initialPassword;
    private final String initialPhone;

    public InitialAdminProvisioningRunner(
            AdminProvisioningService provisioningService,
            @Value("${app.admin.initial-name:System Administrator}") String initialName,
            @Value("${app.admin.initial-email:}") String initialEmail,
            @Value("${app.admin.initial-password:}") String initialPassword,
            @Value("${app.admin.initial-phone:}") String initialPhone
    ) {
        this.provisioningService = provisioningService;
        this.initialName = initialName;
        this.initialEmail = initialEmail;
        this.initialPassword = initialPassword;
        this.initialPhone = initialPhone;
    }

    @Override
    public void run(ApplicationArguments args) {
        provisioningService.provisionInitialAdmin(initialName, initialEmail, initialPassword, initialPhone);
    }
}
