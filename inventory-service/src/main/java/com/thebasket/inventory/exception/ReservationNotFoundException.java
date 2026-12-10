package com.thebasket.inventory.exception;

import java.util.UUID;

public class ReservationNotFoundException extends RuntimeException {

    public ReservationNotFoundException(UUID orderId) {
        super("No reservation found for order " + orderId);
    }
}