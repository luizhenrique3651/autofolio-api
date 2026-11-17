package com.autofolio.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registra {@link LockProperties} ({@code app.lock.timeout}).
 */
@Configuration
@EnableConfigurationProperties(LockProperties.class)
public class LockConfig {
}
