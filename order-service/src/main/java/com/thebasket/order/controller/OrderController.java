package com.thebasket.order.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.thebasket.order.dto.CreateOrderRequest;
import com.thebasket.order.dto.OrderPageResponse;
import com.thebasket.order.dto.OrderResponse;
import com.thebasket.order.exception.InvalidRequestException;
import com.thebasket.order.service.OrderService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private static final String CUSTOMER_ID_HEADER = "X-Customer-Id";
    private static final int MAX_CUSTOMER_ID_LENGTH = 100;

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(
            @RequestHeader(CUSTOMER_ID_HEADER) String customerIdHeader,
            @Valid @RequestBody CreateOrderRequest request) {
        OrderResponse response = orderService.create(customerId(customerIdHeader), request);
        return ResponseEntity.created(URI.create("/api/orders/" + response.id())).body(response);
    }

    @GetMapping("/{id}")
    public OrderResponse get(@RequestHeader(CUSTOMER_ID_HEADER) String customerIdHeader, @PathVariable UUID id) {
        return orderService.get(customerId(customerIdHeader), id);
    }

    @GetMapping
    public OrderPageResponse list(
            @RequestHeader(CUSTOMER_ID_HEADER) String customerIdHeader,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0) {
            throw new InvalidRequestException("page must be 0 or more");
        }
        if (size < 1 || size > 100) {
            throw new InvalidRequestException("size must be between 1 and 100");
        }
        return orderService.list(customerId(customerIdHeader), page, size);
    }

    /**
     * TEMPORARY: login is not built yet, so the caller's identity comes from the X-Customer-Id header.
     * Later the JWT subject (the "sub" claim) will replace this header, and this is the only
     * method that has to change. The customer id must never be taken from the request body.
     * A missing header is already rejected by Spring with 400; this also rejects empty or too long values.
     */
    private String customerId(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            throw new InvalidRequestException(CUSTOMER_ID_HEADER + " must not be empty");
        }
        String customerId = headerValue.trim();
        if (customerId.length() > MAX_CUSTOMER_ID_LENGTH) {
            throw new InvalidRequestException(CUSTOMER_ID_HEADER + " must be at most " + MAX_CUSTOMER_ID_LENGTH + " characters");
        }
        return customerId;
    }
}
