package com.thebasket.order.client.impl;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.thebasket.order.client.InventoryClient;
import com.thebasket.order.client.ReservationOutcome;
import com.thebasket.order.client.ReservationResult;
import com.thebasket.order.client.dto.InventoryReservationRequest;
import com.thebasket.order.client.dto.InventoryReservationResponse;
import com.thebasket.order.dto.response.ApiError;

@Component
public class InventoryClientImpl implements InventoryClient {

    private static final Logger log = LoggerFactory.getLogger(InventoryClientImpl.class);
    private static final String RESERVATION_PATH = "/internal/reservations/{orderId}";

    private final RestClient restClient;

    public InventoryClientImpl(RestClient inventoryRestClient) {
        this.restClient = inventoryRestClient;
    }

    @Override
    public ReservationResult reserve(UUID orderId, String sku, int quantity) {
        try {
            return restClient.put()
                    .uri(RESERVATION_PATH, orderId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new InventoryReservationRequest(sku, quantity))
                    .exchange((request, response) -> toResult(response));
        } catch (RuntimeException e) {
            return unknownBecause("reserve", orderId, e);
        }
    }

    @Override
    public ReservationResult getReservation(UUID orderId) {
        try {
            return restClient.get()
                    .uri(RESERVATION_PATH, orderId)
                    .exchange((request, response) -> toResult(response));
        } catch (RuntimeException e) {
            return unknownBecause("getReservation", orderId, e);
        }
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

        // 400, 409, 5xx or anything else: do not guess.
        return ReservationResult.unknown("Inventory answered HTTP " + status);
    }

    private ReservationResult unknownBecause(String action, UUID orderId, RuntimeException e) {
        // Timeouts and connection errors land here. This is not a failure of the order.
        log.warn("Inventory {} for order {} gave no answer: {}", action, orderId, e.toString());
        return ReservationResult.unknown(e.getClass().getSimpleName());
    }
}