package com.thebasket.order.service.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs the recovery job in the background, every order.recovery.interval-ms milliseconds. */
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
        try {
            recoveryService.recoverPendingOrders();
        } catch (RuntimeException e) {
            // Never let one bad run stop the schedule.
            log.error("Recovery run failed", e);
        }
    }
}