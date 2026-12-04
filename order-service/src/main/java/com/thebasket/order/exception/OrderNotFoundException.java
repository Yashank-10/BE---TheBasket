package com.thebasket.order.exception;

import java.util.UUID;

/** Used both when the order does not exist and when it belongs to someone else. */
public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(UUID id) {
        super("Order not found: " + id);
    }
}
