package com.thebasket.order.client;

public record ReservationResult(ReservationOutcome outcome, String detail) {

    public static ReservationResult of(ReservationOutcome outcome) {
        return new ReservationResult(outcome, null);
    }

    public static ReservationResult unknown(String detail) {
        return new ReservationResult(ReservationOutcome.UNKNOWN, detail);
    }
}