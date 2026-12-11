package com.thebasket.order.client;

import java.util.UUID;

public interface InventoryClient {

     ReservationResult reserve(UUID orderId, String sku, int quantity);

     ReservationResult getReservation(UUID orderId);
}