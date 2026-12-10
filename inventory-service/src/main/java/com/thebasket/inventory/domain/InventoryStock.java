package com.thebasket.inventory.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "inventory_stock")
public class InventoryStock {

    @Id
    @Column(name = "sku", nullable = false, updatable = false)
    private String sku;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InventoryStock() {
        // needed by JPA
    }

    public InventoryStock(String sku, int quantity) {
        this.sku = sku;
        this.quantity = quantity;
        this.updatedAt = Instant.now();
    }

    public void addQuantity(int amount) {
        this.quantity += amount;
        this.updatedAt = Instant.now();
    }
    public void removeQuantity(int amount) {
        this.quantity -= amount;
        this.updatedAt = Instant.now();
    }

    public String getSku() {
        return sku;
    }

    public int getQuantity() {
        return quantity;
    }

    public long getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
