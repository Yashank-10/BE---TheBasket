package com.thebasket.order.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.thebasket.order.client.InventoryClient;
import com.thebasket.order.client.ReservationOutcome;
import com.thebasket.order.client.ReservationResult;
import com.thebasket.order.entity.Order;
import com.thebasket.order.entity.OrderStatus;
import com.thebasket.order.entity.OrderStatusHistory;
import com.thebasket.order.repository.OrderRepository;
import com.thebasket.order.repository.OrderStatusHistoryRepository;
import com.thebasket.order.service.impl.OrderRecoveryService;

/** Recovery logic with Inventory replaced by a mock. The background schedule is switched off. */
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "order.recovery.enabled=false",
        "order.recovery.min-age=0s",
        "order.recovery.batch-size=1000"})
class OrderRecoveryTest {

    @Autowired
    private OrderRecoveryService recovery;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderStatusHistoryRepository historyRepository;

    @MockitoBean
    private InventoryClient inventoryClient;

    @BeforeEach
    void inventoryDoesNotKnowAnythingByDefault() {
        when(inventoryClient.getReservation(any()))
                .thenReturn(ReservationResult.unknown("default in test"));
    }

    private Order pendingOrder(String sku, int quantity) {
        return orderRepository.save(new Order("recovery-" + UUID.randomUUID(), sku, quantity));
    }

    private String lastReason(UUID orderId) {
        List<OrderStatusHistory> rows = historyRepository.findByOrderIdOrderByIdAsc(orderId);
        return rows.get(rows.size() - 1).getReason();
    }

    @Test
    void inventoryHasReservation_orderBecomesConfirmed() {
        Order order = pendingOrder("KB-100", 2);
        when(inventoryClient.getReservation(order.getId()))
                .thenReturn(ReservationResult.of(ReservationOutcome.RESERVED));

        assertThat(recovery.recover(order.getId())).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(lastReason(order.getId())).isEqualTo("Recovered: Stock reserved");
    }

    @Test
    void inventorySaysUnavailable_orderBecomesRejected() {
        Order order = pendingOrder("KB-100", 20);
        when(inventoryClient.getReservation(order.getId()))
                .thenReturn(ReservationResult.of(ReservationOutcome.UNAVAILABLE));

        assertThat(recovery.recover(order.getId())).isEqualTo(OrderStatus.REJECTED);
        assertThat(lastReason(order.getId())).isEqualTo("Recovered: Not enough stock");
    }

    @Test
    void inventoryNeverSawOrder_reserveIsSentAgain_andConfirms() {
        Order order = pendingOrder("KB-100", 2);
        when(inventoryClient.getReservation(order.getId()))
                .thenReturn(ReservationResult.of(ReservationOutcome.RESERVATION_NOT_FOUND));
        when(inventoryClient.reserve(eq(order.getId()), eq("KB-100"), eq(2)))
                .thenReturn(ReservationResult.of(ReservationOutcome.RESERVED));

        assertThat(recovery.recover(order.getId())).isEqualTo(OrderStatus.CONFIRMED);
        verify(inventoryClient).reserve(order.getId(), "KB-100", 2);
    }

    @Test
    void inventoryNeverSawOrder_andSkuUnknown_orderBecomesRejected() {
        Order order = pendingOrder("NOPE-1", 1);
        when(inventoryClient.getReservation(order.getId()))
                .thenReturn(ReservationResult.of(ReservationOutcome.RESERVATION_NOT_FOUND));
        when(inventoryClient.reserve(eq(order.getId()), eq("NOPE-1"), eq(1)))
                .thenReturn(ReservationResult.of(ReservationOutcome.SKU_NOT_FOUND));

        assertThat(recovery.recover(order.getId())).isEqualTo(OrderStatus.REJECTED);
        assertThat(lastReason(order.getId())).isEqualTo("Recovered: Unknown SKU");
    }

    @Test
    void inventoryStillUnknown_orderStaysPending_andNothingIsSent() {
        Order order = pendingOrder("SLOW-100", 1);
        when(inventoryClient.getReservation(order.getId()))
                .thenReturn(ReservationResult.unknown("timeout"));

        assertThat(recovery.recover(order.getId())).isEqualTo(OrderStatus.PENDING_RESERVATION);
        verify(inventoryClient, never()).reserve(any(), any(), anyInt());
        assertThat(historyRepository.findByOrderIdOrderByIdAsc(order.getId())).isEmpty();
    }

    @Test
    void alreadyDecidedOrder_isNotChangedAgain() {
        Order order = pendingOrder("KB-100", 1);
        when(inventoryClient.getReservation(order.getId()))
                .thenReturn(ReservationResult.of(ReservationOutcome.RESERVED));
        assertThat(recovery.recover(order.getId())).isEqualTo(OrderStatus.CONFIRMED);

        // Inventory now says something different, but the order is already decided and must not change.
        when(inventoryClient.getReservation(order.getId()))
                .thenReturn(ReservationResult.of(ReservationOutcome.UNAVAILABLE));
        assertThat(recovery.recover(order.getId())).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(historyRepository.findByOrderIdOrderByIdAsc(order.getId())).hasSize(2);
    }

    @Test
    void scheduledRun_settlesStuckOrders() {
        Order order = pendingOrder("KB-100", 3);
        when(inventoryClient.getReservation(order.getId()))
                .thenReturn(ReservationResult.of(ReservationOutcome.RESERVED));

        recovery.recoverPendingOrders();

        assertThat(orderRepository.findById(order.getId()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CONFIRMED);
    }
}