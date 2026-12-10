package com.thebasket.inventory.dto;

import java.time.Instant;
import java.util.UUID;

import com.thebasket.inventory.domain.Reservation;
import com.thebasket.inventory.domain.ReservationStatus;

public record ReservationResponse(
        UUID orderId, String sku, int quantity, ReservationStatus status, Instant createdAt) {

    public static ReservationResponse from(Reservation reservation) {
        return new ReservationResponse(
                reservation.getOrderId(),
                reservation.getSku(),
                reservation.getQuantity(),
                reservation.getStatus(),
                reservation.getCreatedAt());
    }
}