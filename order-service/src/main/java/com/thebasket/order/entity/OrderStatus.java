package com.thebasket.order.entity;

// The possible states of an order. Must match the CHECK constraint in the database.
public enum OrderStatus {
    PENDING_RESERVATION,
    CONFIRMED,
    REJECTED
}