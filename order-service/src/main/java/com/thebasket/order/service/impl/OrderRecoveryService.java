package com.thebasket.order.service.impl;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.thebasket.order.client.InventoryClient;
import com.thebasket.order.client.ReservationOutcome;
import com.thebasket.order.client.ReservationResult;
import com.thebasket.order.config.RecoveryProperties;
import com.thebasket.order.entity.Order;
import com.thebasket.order.entity.OrderStatus;
import com.thebasket.order.exception.OrderNotFoundException;
import com.thebasket.order.repository.OrderRepository;

/**
 * Settles orders that are still PENDING_RESERVATION, for example because Inventory was slow or down.
 * Asks Inventory what it knows. If Inventory never saw the order (404), it sends the reserve request again.
 */
@Service
public class OrderRecoveryService {

    private static final Logger log = LoggerFactory.getLogger(OrderRecoveryService.class);

    private final OrderRepository orderRepository;
    private final InventoryClient inventoryClient;
    private final ReservationSettler settler;
    private final RecoveryProperties properties;

    public OrderRecoveryService(OrderRepository orderRepository,
                                InventoryClient inventoryClient,
                                ReservationSettler settler,
                                RecoveryProperties properties) {
        this.orderRepository = orderRepository;
        this.inventoryClient = inventoryClient;
        this.settler = settler;
        this.properties = properties;
    }

    /** One run of the job. Returns how many orders were settled. A failing order does not stop the run. */
    public int recoverPendingOrders() {
        Instant olderThan = Instant.now().minus(properties.minAge());
        List<Order> stuck = orderRepository.findByStatusAndUpdatedAtBefore(
                OrderStatus.PENDING_RESERVATION,
                olderThan,
                PageRequest.of(0, properties.batchSize(), Sort.by("updatedAt")));

        int settled = 0;
        for (Order order : stuck) {
            try {
                if (recover(order.getId()) != OrderStatus.PENDING_RESERVATION) {
                    settled++;
                }
            } catch (RuntimeException e) {
                log.warn("Recovery of order {} failed, will try again in the next run: {}", order.getId(), e.toString());
            }
        }
        log.info("Recovery checked {} pending orders, settled {}", stuck.size(), settled);
        return settled;
    }

    /** Recovers one order. Returns its status after the run. */
    public OrderStatus recover(UUID orderId) {
        Order order = orderRepository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        if (order.getStatus() != OrderStatus.PENDING_RESERVATION) {
            return order.getStatus();
        }

        ReservationResult seen = inventoryClient.getReservation(orderId);
        ReservationResult decision = seen;
        if (seen.outcome() == ReservationOutcome.RESERVATION_NOT_FOUND) {
            log.info("Inventory has no reservation for order {}, sending it again", orderId);
            decision = inventoryClient.reserve(orderId, order.getSku(), order.getQuantity());
        }
        Order latest = orderRepository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        if (latest.getStatus() != OrderStatus.PENDING_RESERVATION) {
            return latest.getStatus();
        }
        return settler.settle(orderId, decision, "Recovered: ");
    }
}