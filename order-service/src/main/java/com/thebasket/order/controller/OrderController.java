package com.thebasket.order.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.thebasket.order.dto.request.CreateOrderRequest;
import com.thebasket.order.dto.response.OrderPageResponse;
import com.thebasket.order.dto.response.OrderResponse;
import com.thebasket.order.exception.InvalidRequestException;
import com.thebasket.order.service.OrderService;

import jakarta.validation.Valid;

/**
 * The customer is always taken from the verified access token (its "sub" claim), never from a header or the
 * request body, so a caller cannot act as somebody else. Only users with the CUSTOMER role reach this class
 * (see SecurityConfig).
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateOrderRequest request) {
        OrderResponse response = orderService.create(customerId(jwt), request);
        return ResponseEntity.created(URI.create("/api/orders/" + response.id())).body(response);
    }

    @GetMapping("/{id}")
    public OrderResponse get(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return orderService.get(customerId(jwt), id);
    }

    @GetMapping
    public OrderPageResponse list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0) {
            throw new InvalidRequestException("page must be 0 or more");
        }
        if (size < 1 || size > 100) {
            throw new InvalidRequestException("size must be between 1 and 100");
        }
        return orderService.list(customerId(jwt), page, size);
    }

    /** The Keycloak user id. It is stable (the username can change) and at most 36 characters. */
    private String customerId(Jwt jwt) {
        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new InvalidRequestException("The access token has no subject");
        }
        return subject;
    }
}
