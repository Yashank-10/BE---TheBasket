package com.thebasket.inventory.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.thebasket.inventory.domain.InventoryStock;
import com.thebasket.inventory.dto.StockResponse;
import com.thebasket.inventory.exception.SkuNotFoundException;
import com.thebasket.inventory.repository.InventoryStockRepository;

@Service
public class ReplenishmentService {

    private final InventoryStockRepository stockRepository;

    public ReplenishmentService(InventoryStockRepository stockRepository) {
        this.stockRepository = stockRepository;
    }

    /** Adds stock to an existing SKU. The row is locked, so parallel requests are safe. */
    @Transactional
    public StockResponse replenish(String sku, int quantity) {
        InventoryStock stock = stockRepository.findBySkuForUpdate(sku).orElseThrow(() -> new SkuNotFoundException(sku));
        stock.addQuantity(quantity);
        return InventoryQueryService.toResponse(stock);
    }
}
