package com.thebasket.order.client;

/** What Inventory told us about a reservation. UNKNOWN means "we do not know": never treat it as a failure. */
public enum ReservationOutcome {
    RESERVED,
    UNAVAILABLE,
    SKU_NOT_FOUND,
    RESERVATION_NOT_FOUND,
    UNKNOWN
}