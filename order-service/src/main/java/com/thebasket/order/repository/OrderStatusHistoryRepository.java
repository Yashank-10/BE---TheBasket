package com.thebasket.order.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thebasket.order.entity.OrderStatusHistory;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, Long> {

    boolean existsByOrderId(UUID orderId);

    /** All status changes of one order, oldest first. */
    List<OrderStatusHistory> findByOrderIdOrderByIdAsc(UUID orderId);
}