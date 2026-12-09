package com.thebasket.order.service;

import java.util.UUID;

import com.thebasket.order.dto.request.CreateOrderRequest;
import com.thebasket.order.dto.response.OrderPageResponse;
import com.thebasket.order.dto.response.OrderResponse;

public interface OrderService {

    OrderResponse create(String customerId, CreateOrderRequest request);

    OrderResponse get(String customerId, UUID id);

    OrderPageResponse list(String customerId, int page, int size);
}