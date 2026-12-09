package com.thebasket.order.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thebasket.order.entity.OrderStatusHistory;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, Long> {
}