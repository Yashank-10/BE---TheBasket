package com.thebasket.order.client.dto;

public record InventoryReservationRequest(String sku, int quantity) {
}