package com.thebasket.order.entity;

import java.time.Instant;
import java.util.UUID;

import com.thebasket.order.entity.OrderStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// One customer order. The table is named customer_orders because ORDER is a reserved SQL word.
@Entity
@Table(name = "customer_orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private String customerId;

    @Column(name = "sku", nullable = false, updatable = false)
    private String sku;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private OrderStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Order() {
        // needed by JPA
    }

    public Order(String customerId, String sku, int quantity) {
        this.customerId = customerId;
        this.sku = sku;
        this.quantity = quantity;
        this.status = OrderStatus.PENDING_RESERVATION;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getSku() {
        return sku;
    }

    public int getQuantity() {
        return quantity;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /**
     * Moves the order out of PENDING_RESERVATION to CONFIRMED or REJECTED.
     * A decided order never changes again.
     */
    public void changeStatusTo(OrderStatus newStatus) {
        if (status != OrderStatus.PENDING_RESERVATION) {
            throw new IllegalStateException("Order " + id + " is already " + status + ", cannot become " + newStatus);
        }
        if (newStatus == OrderStatus.PENDING_RESERVATION) {
            throw new IllegalArgumentException("An order cannot go back to PENDING_RESERVATION");
        }
        this.status = newStatus;
        this.updatedAt = Instant.now();
    }
}