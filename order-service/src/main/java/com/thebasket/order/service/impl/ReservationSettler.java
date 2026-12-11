package com.thebasket.order.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.thebasket.order.client.ReservationOutcome;
import com.thebasket.order.client.ReservationResult;
import com.thebasket.order.entity.OrderStatus;
import com.thebasket.order.service.OrderStatusService;

/**
 * The one place that turns Inventory's answer into an order status.
 * Used by the normal request path and by the recovery job, so both always agree.
 */
@Component
public class ReservationSettler {

    private final OrderStatusService orderStatusService;

    public ReservationSettler(OrderStatusService orderStatusService) {
        this.orderStatusService = orderStatusService;
    }

    /**
     * Returns the resulting status. PENDING_RESERVATION means "not decided yet" and leaves the order untouched.
     * reasonPrefix is added to the history reason, for example "Recovered: ".
     */
    public OrderStatus settle(UUID orderId, ReservationResult result, String reasonPrefix) {
        ReservationOutcome outcome = result.outcome();
        switch (outcome) {
            case RESERVED -> {
                orderStatusService.changeStatus(orderId, OrderStatus.CONFIRMED, reasonPrefix + "Stock reserved");
                return OrderStatus.CONFIRMED;
            }
            case UNAVAILABLE -> {
                orderStatusService.changeStatus(orderId, OrderStatus.REJECTED, reasonPrefix + "Not enough stock");
                return OrderStatus.REJECTED;
            }
            case SKU_NOT_FOUND -> {
                orderStatusService.changeStatus(orderId, OrderStatus.REJECTED, reasonPrefix + "Unknown SKU");
                return OrderStatus.REJECTED;
            }
            default -> {
                return OrderStatus.PENDING_RESERVATION;
            }
        }
    }
}