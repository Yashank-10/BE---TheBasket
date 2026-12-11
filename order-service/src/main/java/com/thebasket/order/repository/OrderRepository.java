package com.thebasket.order.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thebasket.order.entity.Order;
import com.thebasket.order.entity.OrderStatus;

import jakarta.persistence.LockModeType;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    // Both queries filter by customer, so one customer can never read another customer's order.
    Optional<Order> findByIdAndCustomerId(UUID id, String customerId);

    Page<Order> findByCustomerId(String customerId, Pageable pageable);

    /** Orders in this status that have not changed since before the given time. Used by the recovery job. */
    List<Order> findByStatusAndUpdatedAtBefore(OrderStatus status, Instant updatedAt, Pageable pageable);

    // Locks the row so two callers (a new request and the recovery job) cannot change the same order together.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") UUID id);
}