package com.thebasket.inventory.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.thebasket.inventory.domain.InventoryStock;
import com.thebasket.inventory.domain.Reservation;
import com.thebasket.inventory.domain.ReservationStatus;
import com.thebasket.inventory.dto.ReservationRequest;
import com.thebasket.inventory.dto.ReservationResponse;
import com.thebasket.inventory.exception.IdempotencyConflictException;
import com.thebasket.inventory.exception.ReservationNotFoundException;
import com.thebasket.inventory.exception.SkuNotFoundException;
import com.thebasket.inventory.repository.InventoryStockRepository;
import com.thebasket.inventory.repository.ReservationRepository;

@Service
public class ReservationService {

    private final InventoryStockRepository stockRepository;
    private final ReservationRepository reservationRepository;

    public ReservationService(InventoryStockRepository stockRepository,
                              ReservationRepository reservationRepository) {
        this.stockRepository = stockRepository;
        this.reservationRepository = reservationRepository;
    }

    /**
     * One transaction: lock the stock row, check for an earlier decision, change stock, save the decision.
     * Same order ID + same details = same saved answer (safe to retry).
     * Same order ID + different details = 409.
     */
    @Transactional
    public ReservationResponse reserve(UUID orderId, ReservationRequest request) {
        String sku = request.sku();
        int quantity = request.quantity();

        // 1. Lock the row first. Two requests for the same SKU now wait for each other.
        InventoryStock stock = stockRepository.findBySkuForUpdate(sku)
                .orElseThrow(() -> new SkuNotFoundException(sku));

        // 2. Did we already decide for this order?
        String requestHash = hash(sku, quantity);
        Optional<Reservation> existing = reservationRepository.findById(orderId);
        if (existing.isPresent()) {
            Reservation saved = existing.get();
            if (!saved.getRequestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(orderId);
            }
            return ReservationResponse.from(saved);
        }

        // 3. New order: reserve if there is enough stock, otherwise say UNAVAILABLE (stock is not changed).
        ReservationStatus status;
        if (stock.getQuantity() >= quantity) {
            stock.removeQuantity(quantity);
            status = ReservationStatus.RESERVED;
        } else {
            status = ReservationStatus.UNAVAILABLE;
        }

        // 4. Save the decision in the same transaction as the stock change.
        Reservation saved = reservationRepository.save(new Reservation(orderId, sku, quantity, status, requestHash));
        return ReservationResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public ReservationResponse get(UUID orderId) {
        Reservation reservation = reservationRepository.findById(orderId)
                .orElseThrow(() -> new ReservationNotFoundException(orderId));
        return ReservationResponse.from(reservation);
    }

    private static String hash(String sku, int quantity) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((sku + ":" + quantity).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}