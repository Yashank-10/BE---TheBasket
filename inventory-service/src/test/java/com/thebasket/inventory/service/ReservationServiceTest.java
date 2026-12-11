package com.thebasket.inventory.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.thebasket.inventory.domain.InventoryStock;
import com.thebasket.inventory.domain.Reservation;
import com.thebasket.inventory.domain.ReservationStatus;
import com.thebasket.inventory.dto.ReservationRequest;
import com.thebasket.inventory.dto.ReservationResponse;
import com.thebasket.inventory.exception.IdempotencyConflictException;
import com.thebasket.inventory.repository.InventoryStockRepository;
import com.thebasket.inventory.repository.ReservationRepository;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    private static final String SKU = "KB-100";

    @Mock
    private InventoryStockRepository stockRepository;

    @Mock
    private ReservationRepository reservationRepository;

    private ReservationService service;
    private final UUID orderId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ReservationService(stockRepository, reservationRepository);
    }

    // Test 1: the same request sent twice reduces the stock only once.
    @Test
    void sameRequestTwice_reducesStockOnlyOnce() {
        InventoryStock stock = new InventoryStock(SKU, 5);
        when(stockRepository.findBySkuForUpdate(SKU)).thenReturn(Optional.of(stock));
        when(reservationRepository.findById(orderId)).thenReturn(Optional.empty());
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));
        ReservationRequest request = new ReservationRequest(SKU, 2);

        ReservationResponse first = service.reserve(orderId, request);

        ArgumentCaptor<Reservation> captor = ArgumentCaptor.forClass(Reservation.class);
        verify(reservationRepository).save(captor.capture());
        when(reservationRepository.findById(orderId)).thenReturn(Optional.of(captor.getValue()));

        ReservationResponse second = service.reserve(orderId, request);

        assertEquals(ReservationStatus.RESERVED, first.status());
        assertEquals(ReservationStatus.RESERVED, second.status());
        assertEquals(3, stock.getQuantity());
        verify(reservationRepository, times(1)).save(any(Reservation.class));
    }

    // Test 2: the same order ID with different details is a conflict (409).
    @Test
    void sameOrderIdWithDifferentDetails_throwsConflict() {
        InventoryStock stock = new InventoryStock(SKU, 5);
        when(stockRepository.findBySkuForUpdate(SKU)).thenReturn(Optional.of(stock));
        when(reservationRepository.findById(orderId)).thenReturn(Optional.empty());
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        service.reserve(orderId, new ReservationRequest(SKU, 2));

        ArgumentCaptor<Reservation> captor = ArgumentCaptor.forClass(Reservation.class);
        verify(reservationRepository).save(captor.capture());
        when(reservationRepository.findById(orderId)).thenReturn(Optional.of(captor.getValue()));

        assertThrows(IdempotencyConflictException.class,
                () -> service.reserve(orderId, new ReservationRequest(SKU, 3)));
        assertEquals(3, stock.getQuantity());
    }

    // Test 3: not enough stock gives UNAVAILABLE and the stock does not change.
    @Test
    void notEnoughStock_isUnavailableAndStockUnchanged() {
        InventoryStock stock = new InventoryStock(SKU, 3);
        when(stockRepository.findBySkuForUpdate(SKU)).thenReturn(Optional.of(stock));
        when(reservationRepository.findById(orderId)).thenReturn(Optional.empty());
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        ReservationResponse response = service.reserve(orderId, new ReservationRequest(SKU, 5));

        assertEquals(ReservationStatus.UNAVAILABLE, response.status());
        assertEquals(3, stock.getQuantity());
    }
}