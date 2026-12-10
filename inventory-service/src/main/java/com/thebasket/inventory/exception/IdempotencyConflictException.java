package com.thebasket.inventory.exception;

import java.util.UUID;

public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(UUID orderId) {
        super("Order " + orderId + " already has a reservation with different details");
    }
}