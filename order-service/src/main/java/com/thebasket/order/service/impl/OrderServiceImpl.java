//package com.thebasket.order.service.impl;
//
//import java.util.UUID;
//
//import org.slf4j.Logger;
//import org.slf4j.LoggerFactory;
//import org.springframework.data.domain.Page;
//import org.springframework.data.domain.PageRequest;
//import org.springframework.data.domain.Sort;
//import org.springframework.stereotype.Service;
//import org.springframework.transaction.PlatformTransactionManager;
//import org.springframework.transaction.annotation.Transactional;
//import org.springframework.transaction.support.TransactionTemplate;
//
//import com.thebasket.order.client.InventoryClient;
//import com.thebasket.order.client.ReservationOutcome;
//import com.thebasket.order.client.ReservationResult;
//import com.thebasket.order.dto.request.CreateOrderRequest;
//import com.thebasket.order.dto.response.OrderPageResponse;
//import com.thebasket.order.dto.response.OrderResponse;
//import com.thebasket.order.entity.Order;
//import com.thebasket.order.entity.OrderStatus;
//import com.thebasket.order.entity.OrderStatusHistory;
//import com.thebasket.order.exception.OrderNotFoundException;
//import com.thebasket.order.repository.OrderRepository;
//import com.thebasket.order.repository.OrderStatusHistoryRepository;
//import com.thebasket.order.service.OrderService;
//import com.thebasket.order.service.OrderStatusService;
//
//@Service
//public class OrderServiceImpl implements OrderService {
//
//    private static final Logger log = LoggerFactory.getLogger(OrderServiceImpl.class);
//    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
//
//    private final OrderRepository orderRepository;
//    private final OrderStatusHistoryRepository historyRepository;
//    private final InventoryClient inventoryClient;
//    private final OrderStatusService orderStatusService;
//    private final TransactionTemplate tx;
//
//    public OrderServiceImpl(OrderRepository orderRepository,
//                            OrderStatusHistoryRepository historyRepository,
//                            InventoryClient inventoryClient,
//                            OrderStatusService orderStatusService,
//                            PlatformTransactionManager transactionManager) {
//        this.orderRepository = orderRepository;
//        this.historyRepository = historyRepository;
//        this.inventoryClient = inventoryClient;
//        this.orderStatusService = orderStatusService;
//        this.tx = new TransactionTemplate(transactionManager);
//    }
//
//    @Override
//    @Transactional
//    public OrderResponse create(String customerId, CreateOrderRequest request) {
//        // 1. Save the order as PENDING_RESERVATION and commit it.
//        Order saved = tx.execute(status -> {
//            Order order = orderRepository.save(new Order(customerId, request.sku(), request.quantity()));
//            historyRepository.save(
//                    new OrderStatusHistory(order.getId(), null, OrderStatus.PENDING_RESERVATION, "Order created"));
//            return order;
//        });
//
//        // 2. Ask Inventory. The client already applies the 1s connect and 3s read timeouts.
//        ReservationResult result = inventoryClient.reserve(saved.getId(), saved.getSku(), saved.getQuantity());
//        ReservationOutcome outcome = result.outcome();
//
//        // 3. Turn a clear answer into a final status. Anything unclear stays PENDING_RESERVATION.
//        switch (outcome) {
//            case RESERVED -> decide(saved.getId(), OrderStatus.CONFIRMED, "Stock reserved");
//            case UNAVAILABLE -> decide(saved.getId(), OrderStatus.REJECTED, "Not enough stock");
//            case SKU_NOT_FOUND -> decide(saved.getId(), OrderStatus.REJECTED, "Unknown SKU");
//            default -> log.warn("Order {} stays PENDING_RESERVATION, Inventory outcome: {} ({})",
//                    saved.getId(), outcome, result.detail());
//        }
//
//        // 4. Read the order again so the response shows the latest status.
//        Order latest = orderRepository.findById(saved.getId())
//                .orElseThrow(() -> new OrderNotFoundException(saved.getId()));
//        return toResponse(latest);
//    }
//
//    private void decide(UUID orderId, OrderStatus newStatus, String reason) {
//        try {
//            orderStatusService.changeStatus(orderId, newStatus, reason);
//        } catch (IllegalStateException e) {
//            log.warn("Order {} was already decided differently: {}", orderId, e.getMessage());
//        }
//    }
//
//    @Override
//    @Transactional(readOnly = true)
//    public OrderResponse get(String customerId, UUID id) {
//        Order order = orderRepository.findByIdAndCustomerId(id, customerId)
//                .orElseThrow(() -> new OrderNotFoundException(id));
//        return toResponse(order);
//    }
//
//    @Override
//    @Transactional(readOnly = true)
//    public OrderPageResponse list(String customerId, int page, int size) {
//        Page<Order> result = orderRepository.findByCustomerId(customerId, PageRequest.of(page, size, NEWEST_FIRST));
//        return new OrderPageResponse(
//                result.getContent().stream().map(this::toResponse).toList(),
//                result.getNumber(),
//                result.getSize(),
//                result.getTotalElements(),
//                result.getTotalPages());
//    }
//
//    private OrderResponse toResponse(Order order) {
//        return new OrderResponse(
//                order.getId(), order.getSku(), order.getQuantity(), order.getStatus(), order.getCreatedAt());
//    }
//}

package com.thebasket.order.service.impl;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.thebasket.order.client.InventoryClient;
import com.thebasket.order.client.ReservationResult;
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
    private final InventoryClient inventoryClient;
    private final ReservationSettler settler;
    private final TransactionTemplate transactionTemplate;

    public OrderServiceImpl(OrderRepository orderRepository,
                            OrderStatusHistoryRepository historyRepository,
                            InventoryClient inventoryClient,
                            ReservationSettler settler,
                            TransactionTemplate transactionTemplate) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
        this.inventoryClient = inventoryClient;
        this.settler = settler;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Three phases. The database transaction is never open while Inventory is called:
     * 1. save the order as PENDING_RESERVATION and commit,
     * 2. ask Inventory (this may take up to 3 seconds),
     * 3. move the order to CONFIRMED or REJECTED in a new short transaction.
     * If Inventory does not answer clearly, the order stays PENDING_RESERVATION for the recovery job.
     */
    @Override
    public OrderResponse create(String customerId, CreateOrderRequest request) {
        Order order = transactionTemplate.execute(status -> {
            Order saved = orderRepository.save(new Order(customerId, request.sku(), request.quantity()));
            historyRepository.save(
                    new OrderStatusHistory(saved.getId(), null, OrderStatus.PENDING_RESERVATION, "Order created"));
            return saved;
        });

        ReservationResult result = inventoryClient.reserve(order.getId(), order.getSku(), order.getQuantity());
        OrderStatus finalStatus = settler.settle(order.getId(), result, "");

        return new OrderResponse(
                order.getId(), order.getSku(), order.getQuantity(), finalStatus, order.getCreatedAt());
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