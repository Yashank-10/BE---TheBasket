package com.thebasket.order.dto;

import java.time.Instant;
import java.util.UUID;

import com.thebasket.order.domain.OrderStatus;

public record OrderResponse(UUID id, String sku, int quantity, OrderStatus status, Instant createdAt) {
}
