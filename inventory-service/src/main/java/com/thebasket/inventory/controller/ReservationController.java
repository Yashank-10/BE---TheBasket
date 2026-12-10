package com.thebasket.inventory.controller;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.thebasket.inventory.dto.ReservationRequest;
import com.thebasket.inventory.dto.ReservationResponse;
import com.thebasket.inventory.service.ReservationService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/internal/reservations")
public class ReservationController {

    private final ReservationService reservationService;
    private final String delaySku;
    private final long delayMs;

    public ReservationController(ReservationService reservationService,
                                 @Value("${inventory.delay.sku:SLOW-100}") String delaySku,
                                 @Value("${inventory.delay.ms:8000}") long delayMs) {
        this.reservationService = reservationService;
        this.delaySku = delaySku;
        this.delayMs = delayMs;
    }

    @PutMapping("/{orderId}")
    public ReservationResponse reserve(@PathVariable UUID orderId,
                                       @Valid @RequestBody ReservationRequest request) {
        // The transaction is already committed when this line finishes.
        ReservationResponse response = reservationService.reserve(orderId, request);
        // Demo only: the answer is slow AFTER the data is saved, so the caller may time out.
        if (request.sku().equals(delaySku) && delayMs > 0) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return response;
    }

    @GetMapping("/{orderId}")
    public ReservationResponse get(@PathVariable UUID orderId) {
        return reservationService.get(orderId);
    }
}