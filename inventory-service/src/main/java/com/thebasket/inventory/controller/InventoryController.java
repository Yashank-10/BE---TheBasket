package com.thebasket.inventory.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.thebasket.inventory.dto.ReplenishmentRequest;
import com.thebasket.inventory.dto.StockResponse;
import com.thebasket.inventory.service.InventoryQueryService;
import com.thebasket.inventory.service.ReplenishmentService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private final InventoryQueryService queryService;
    private final ReplenishmentService replenishmentService;

    public InventoryController(InventoryQueryService queryService, ReplenishmentService replenishmentService) {
        this.queryService = queryService;
        this.replenishmentService = replenishmentService;
    }

    @GetMapping("/{sku}")
    public StockResponse getStock(@PathVariable String sku) {
        return queryService.getStock(sku);
    }

    @PostMapping("/{sku}/replenishments")
    public StockResponse replenish(@PathVariable String sku, @Valid @RequestBody ReplenishmentRequest request) {
        return replenishmentService.replenish(sku, request.quantity());
    }
}
