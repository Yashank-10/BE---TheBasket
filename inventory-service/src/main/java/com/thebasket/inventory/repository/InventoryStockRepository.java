package com.thebasket.inventory.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thebasket.inventory.domain.InventoryStock;

import jakarta.persistence.LockModeType;

public interface InventoryStockRepository extends JpaRepository<InventoryStock, String> {

    // Locks the row until the transaction ends, so two requests cannot change stock at the same time.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InventoryStock s where s.sku = :sku")
    Optional<InventoryStock> findBySkuForUpdate(@Param("sku") String sku);
}
