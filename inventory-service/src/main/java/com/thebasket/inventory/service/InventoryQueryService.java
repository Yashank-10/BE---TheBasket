package com.thebasket.inventory.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.thebasket.inventory.domain.InventoryStock;
import com.thebasket.inventory.dto.StockResponse;
import com.thebasket.inventory.exception.SkuNotFoundException;
import com.thebasket.inventory.repository.InventoryStockRepository;

@Service
public class InventoryQueryService {

    private final InventoryStockRepository stockRepository;

    public InventoryQueryService(InventoryStockRepository stockRepository) {
        this.stockRepository = stockRepository;
    }

    @Transactional(readOnly = true)
    public StockResponse getStock(String sku) {
        InventoryStock stock = stockRepository.findById(sku).orElseThrow(() -> new SkuNotFoundException(sku));
        return toResponse(stock);
    }

    static StockResponse toResponse(InventoryStock stock) {
        return new StockResponse(stock.getSku(), stock.getQuantity(), stock.getUpdatedAt());
    }
}
