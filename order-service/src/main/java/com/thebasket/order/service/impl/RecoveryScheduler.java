package com.thebasket.order.service.impl;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.thebasket.order.config.CorrelationIdFilter;

/** Runs the recovery job in the background. Each run gets its own correlation id, so its logs can be grouped. */
@Component
@ConditionalOnProperty(prefix = "order.recovery", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RecoveryScheduler {

    private static final Logger log = LoggerFactory.getLogger(RecoveryScheduler.class);

    private final OrderRecoveryService recoveryService;

    public RecoveryScheduler(OrderRecoveryService recoveryService) {
        this.recoveryService = recoveryService;
    }

    @Scheduled(fixedDelayString = "${order.recovery.interval-ms:15000}",
            initialDelayString = "${order.recovery.interval-ms:15000}")
    public void run() {
        MDC.put(CorrelationIdFilter.MDC_KEY, "recovery-" + UUID.randomUUID());
        try {
            recoveryService.recoverPendingOrders();
        } catch (RuntimeException e) {
            // Never let one bad run stop the schedule.
            log.error("Recovery run failed", e);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }
}