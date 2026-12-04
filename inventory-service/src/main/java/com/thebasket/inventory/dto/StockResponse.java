package com.thebasket.inventory.dto;

import java.time.Instant;

public record StockResponse(String sku, int quantity, Instant updatedAt) {
}
