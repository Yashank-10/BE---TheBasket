package com.thebasket.order.service;

import java.util.UUID;

import com.thebasket.order.entity.OrderStatus;

/** Changes the status of an order and writes the history row. Used after Inventory has decided. */
public interface OrderStatusService {

    /**
     * Moves a PENDING_RESERVATION order to newStatus and records the change in order_status_history.
     *
     * @return true if the status changed, false if the order already had newStatus (safe to call twice)
     * @throws com.thebasket.order.exception.OrderNotFoundException if the order does not exist
     * @throws IllegalStateException if the order was already decided differently
     */
    boolean changeStatus(UUID orderId, OrderStatus newStatus, String reason);
}