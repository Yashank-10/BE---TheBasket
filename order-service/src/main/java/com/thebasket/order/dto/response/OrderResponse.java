package com.thebasket.order.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.thebasket.order.entity.OrderStatus;
// One order as the client sees it. The customer id is not returned. */
public record OrderResponse(UUID id, String sku, int quantity, OrderStatus status, Instant createdAt) {
}
