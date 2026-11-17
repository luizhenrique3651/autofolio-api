package com.autofolio.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Habilita {@code @Scheduled} (limpeza de tokens expirados).
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
