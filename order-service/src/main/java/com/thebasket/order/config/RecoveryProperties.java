package com.thebasket.order.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings under order.recovery in application.yml. */
@ConfigurationProperties(prefix = "order.recovery")
public record RecoveryProperties(
        /** false turns the background job off (tests do this). The recovery code still exists. */
        @DefaultValue("true") boolean enabled,
        /** Time between two runs of the job. */
        @DefaultValue("15000") long intervalMs,
        /** Only orders that did not change for this long are checked, so they are not raced by a live request. */
        @DefaultValue("30s") Duration minAge,
        /** Maximum number of orders checked per run. */
        @DefaultValue("50") int batchSize) {
}