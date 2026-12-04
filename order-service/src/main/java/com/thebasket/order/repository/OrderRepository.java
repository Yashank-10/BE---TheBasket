package com.thebasket.order.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.thebasket.order.domain.Order;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    // Both queries filter by customer, so one customer can never read another customer's order.
    Optional<Order> findByIdAndCustomerId(UUID id, String customerId);

    Page<Order> findByCustomerId(String customerId, Pageable pageable);
}
