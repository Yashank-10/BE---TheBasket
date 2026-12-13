package com.thebasket.order.client.impl;

import java.net.ConnectException;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.thebasket.order.client.InventoryClient;
import com.thebasket.order.client.ReservationOutcome;
import com.thebasket.order.client.ReservationResult;
import com.thebasket.order.client.dto.InventoryReservationRequest;
import com.thebasket.order.client.dto.InventoryReservationResponse;
import com.thebasket.order.config.InventoryClientProperties;
import com.thebasket.order.dto.response.ApiError;

@Component
public class InventoryClientImpl implements InventoryClient {

    private static final Logger log = LoggerFactory.getLogger(InventoryClientImpl.class);
    private static final String RESERVATION_PATH = "/internal/reservations/{orderId}";

    private final RestClient restClient;
    private final InventoryClientProperties properties;

    @Autowired
    public InventoryClientImpl(RestClient inventoryRestClient, InventoryClientProperties properties) {
        if (properties.maxAttempts() < 1) {
            throw new IllegalArgumentException("inventory.client.max-attempts must be at least 1");
        }
        if (properties.retryDelay().isNegative()) {
            throw new IllegalArgumentException("inventory.client.retry-delay must not be negative");
        }
        this.restClient = inventoryRestClient;
        this.properties = properties;
    }

    @Override
    public ReservationResult reserve(UUID orderId, String sku, int quantity) {
        return executeWithRetry("reserve", orderId, () -> restClient.put()
                .uri(RESERVATION_PATH, orderId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new InventoryReservationRequest(sku, quantity))
                .exchange((request, response) -> toResult(response)));
    }

    @Override
    public ReservationResult getReservation(UUID orderId) {
        return executeWithRetry("getReservation", orderId, () -> restClient.get()
                .uri(RESERVATION_PATH, orderId)
                .exchange((request, response) -> toResult(response)));
    }

    private ReservationResult executeWithRetry(
            String action, UUID orderId, Supplier<ReservationResult> request) {
        for (int attempt = 1; attempt <= properties.maxAttempts(); attempt++) {
            try {
                return request.get();
            } catch (RuntimeException e) {
                if (!isConnectionRefused(e) || attempt == properties.maxAttempts()) {
                    return unknownBecause(action, orderId, e);
                }
                try {
                    Thread.sleep(properties.retryDelay().toMillis());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return unknownBecause(action, orderId, interrupted);
                }
            }
        }
        throw new IllegalStateException("Inventory client must be configured for at least one attempt");
    }

    private boolean isConnectionRefused(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectException) {
                return true;
            }
        }
        return false;
    }

    /** Reads the HTTP answer without throwing for 4xx/5xx, so every case maps to one outcome. */
    private ReservationResult toResult(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response)
            throws java.io.IOException {
        int status = response.getStatusCode().value();

        if (status == 200) {
            InventoryReservationResponse body = response.bodyTo(InventoryReservationResponse.class);
            if (body == null || body.status() == null) {
                return ReservationResult.unknown("Inventory answered 200 without a status");
            }
            return switch (body.status()) {
                case RESERVED -> ReservationResult.of(ReservationOutcome.RESERVED);
                case UNAVAILABLE -> ReservationResult.of(ReservationOutcome.UNAVAILABLE);
            };
        }

        if (status == 404) {
            ApiError error = response.bodyTo(ApiError.class);
            String code = error == null ? null : error.code();
            if ("SKU_NOT_FOUND".equals(code)) {
                return ReservationResult.of(ReservationOutcome.SKU_NOT_FOUND);
            }
            if ("RESERVATION_NOT_FOUND".equals(code)) {
                return ReservationResult.of(ReservationOutcome.RESERVATION_NOT_FOUND);
            }
        }

        if (status == 401 || status == 403) {
            // Our service token was refused. That is a configuration problem, not an answer about the order.
            log.error("Inventory refused our service token (HTTP {}). Check the order-service client in Keycloak.", status);
        }

        // 400, 401, 403, 409, 5xx or anything else: do not guess.
        return ReservationResult.unknown("Inventory answered HTTP " + status);
    }

    private ReservationResult unknownBecause(String action, UUID orderId, Throwable e) {
        // Timeouts and connection errors land here. This is not a failure of the order.
        log.warn("Inventory {} for order {} gave no answer: {}", action, orderId, e.toString());
        return ReservationResult.unknown(e.getClass().getSimpleName());
    }
}