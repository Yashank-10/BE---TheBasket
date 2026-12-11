package com.thebasket.order.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.thebasket.order.entity.Order;
import com.thebasket.order.entity.OrderStatus;
import com.thebasket.order.entity.OrderStatusHistory;
import com.thebasket.order.exception.OrderNotFoundException;
import com.thebasket.order.repository.OrderRepository;
import com.thebasket.order.repository.OrderStatusHistoryRepository;
import com.thebasket.order.service.OrderStatusService;

@Service
public class OrderStatusServiceImpl implements OrderStatusService {

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;

    public OrderStatusServiceImpl(OrderRepository orderRepository, OrderStatusHistoryRepository historyRepository) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
    }

    /** One short transaction: lock the order, change the status, write the history row. */
    @Override
    @Transactional
    public boolean changeStatus(UUID orderId, OrderStatus newStatus, String reason) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        if (order.getStatus() == newStatus) {
            return false; // already done, for example the recovery job came second
        }

        OrderStatus oldStatus = order.getStatus();
        if (oldStatus == OrderStatus.PENDING_RESERVATION && !historyRepository.existsByOrderId(orderId)) {
            historyRepository.save(new OrderStatusHistory(
                    orderId, null, OrderStatus.PENDING_RESERVATION, "Order created"));
        }
        order.changeStatusTo(newStatus); // throws if the order was already decided differently
        historyRepository.save(new OrderStatusHistory(orderId, oldStatus, newStatus, reason));
        return true;
    }
}