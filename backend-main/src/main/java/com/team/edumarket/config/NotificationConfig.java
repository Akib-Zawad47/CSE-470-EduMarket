package com.team.edumarket.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Feature 14 setup.
 *  - turns on @Scheduled background jobs (the dispatcher and the auto-scanner)
 *  - loads notifications.properties (every value can be overridden by an environment variable)
 */
@Configuration
@EnableScheduling
@PropertySource("classpath:notifications.properties")
public class NotificationConfig {
}
