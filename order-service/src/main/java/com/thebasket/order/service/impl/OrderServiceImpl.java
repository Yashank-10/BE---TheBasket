package com.thebasket.order.service.impl;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.thebasket.order.dto.request.CreateOrderRequest;
import com.thebasket.order.dto.response.OrderPageResponse;
import com.thebasket.order.dto.response.OrderResponse;
import com.thebasket.order.entity.Order;
import com.thebasket.order.entity.OrderStatus;
import com.thebasket.order.entity.OrderStatusHistory;
import com.thebasket.order.exception.OrderNotFoundException;
import com.thebasket.order.repository.OrderRepository;
import com.thebasket.order.repository.OrderStatusHistoryRepository;
import com.thebasket.order.service.OrderService;

@Service
public class OrderServiceImpl implements OrderService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;

    public OrderServiceImpl(OrderRepository orderRepository, OrderStatusHistoryRepository historyRepository) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
    }

    @Override
    @Transactional
    public OrderResponse create(String customerId, CreateOrderRequest request) {
        Order order = orderRepository.save(new Order(customerId, request.sku(), request.quantity()));
        historyRepository.save(
                new OrderStatusHistory(order.getId(), null, OrderStatus.PENDING_RESERVATION, "Order created"));
        return toResponse(order);
    }


    @Override
    @Transactional(readOnly = true)
    public OrderResponse get(String customerId, UUID id) {
        Order order = orderRepository.findByIdAndCustomerId(id, customerId)
                .orElseThrow(() -> new OrderNotFoundException(id));
        return toResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderPageResponse list(String customerId, int page, int size) {
        Page<Order> result = orderRepository.findByCustomerId(customerId, PageRequest.of(page, size, NEWEST_FIRST));
        return new OrderPageResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    private OrderResponse toResponse(Order order) {
        return new OrderResponse(
                order.getId(), order.getSku(), order.getQuantity(), order.getStatus(), order.getCreatedAt());
    }
}