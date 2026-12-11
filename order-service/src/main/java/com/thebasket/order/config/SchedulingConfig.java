package com.thebasket.order.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on @Scheduled only when the recovery job is enabled. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "order.recovery", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}