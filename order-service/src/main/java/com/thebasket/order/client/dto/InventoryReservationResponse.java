package com.thebasket.order.client.dto;

import java.time.Instant;
import java.util.UUID;

/** Answer of Inventory for PUT and GET /internal/reservations/{orderId}. */
public record InventoryReservationResponse(
        UUID orderId, String sku, int quantity, InventoryReservationStatus status, Instant createdAt) {
}