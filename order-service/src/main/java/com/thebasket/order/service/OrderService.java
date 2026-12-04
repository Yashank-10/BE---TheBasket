package com.thebasket.order.service;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.thebasket.order.domain.Order;
import com.thebasket.order.domain.OrderStatus;
import com.thebasket.order.domain.OrderStatusHistory;
import com.thebasket.order.dto.CreateOrderRequest;
import com.thebasket.order.dto.OrderPageResponse;
import com.thebasket.order.dto.OrderResponse;
import com.thebasket.order.exception.OrderNotFoundException;
import com.thebasket.order.repository.OrderRepository;
import com.thebasket.order.repository.OrderStatusHistoryRepository;

@Service
public class OrderService {

    // Newest first. When two orders have the same time, the bigger id comes first.
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;

    public OrderService(OrderRepository orderRepository, OrderStatusHistoryRepository historyRepository) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
    }

    /** Saves the order and its first history row in one transaction: both are saved or none. */
    @Transactional
    public OrderResponse create(String customerId, CreateOrderRequest request) {
        Order order = orderRepository.save(new Order(customerId, request.sku(), request.quantity()));
        historyRepository.save(new OrderStatusHistory(order.getId(), null, OrderStatus.PENDING_RESERVATION, "Order created"));
        return toResponse(order);
    }

    /** An order of another customer looks the same as an order that does not exist (404). */
    @Transactional(readOnly = true)
    public OrderResponse get(String customerId, UUID id) {
        Order order = orderRepository.findByIdAndCustomerId(id, customerId).orElseThrow(() -> new OrderNotFoundException(id));
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public OrderPageResponse list(String customerId, int page, int size) {
        Page<Order> result = orderRepository.findByCustomerId(customerId, PageRequest.of(page, size, NEWEST_FIRST));
        return new OrderPageResponse(
                result.getContent().stream().map(OrderService::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    static OrderResponse toResponse(Order order) {
        return new OrderResponse(order.getId(), order.getSku(), order.getQuantity(), order.getStatus(), order.getCreatedAt());
    }
}
