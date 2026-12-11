package com.thebasket.order.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;
import com.thebasket.order.client.impl.InventoryClientImpl;
import com.thebasket.order.config.InventoryClientConfig;
import com.thebasket.order.config.InventoryClientProperties;

/** Checks the Inventory client against a small fake HTTP server. No Spring context and no database needed. */
class InventoryClientImplTest {

    private static final String RESERVED_JSON = reservationJson("RESERVED");
    private static final String UNAVAILABLE_JSON = reservationJson("UNAVAILABLE");

    private HttpServer server;
    private final AtomicReference<String> seenMethod = new AtomicReference<>();
    private final AtomicReference<String> seenPath = new AtomicReference<>();
    private final AtomicReference<String> seenBody = new AtomicReference<>();
    private final AtomicInteger hits = new AtomicInteger();

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void reserve_sendsPutWithSkuAndQuantity_andMapsReserved() throws Exception {
        UUID orderId = UUID.randomUUID();
        InventoryClient client = clientFor(serve(200, RESERVED_JSON, 0), Duration.ofSeconds(2));

        ReservationResult result = client.reserve(orderId, "KB-100", 2);

        assertThat(result.outcome()).isEqualTo(ReservationOutcome.RESERVED);
        assertThat(seenMethod.get()).isEqualTo("PUT");
        assertThat(seenPath.get()).isEqualTo("/internal/reservations/" + orderId);
        assertThat(seenBody.get()).contains("\"sku\":\"KB-100\"").contains("\"quantity\":2");
    }

    @Test
    void reserve_mapsUnavailable() throws Exception {
        InventoryClient client = clientFor(serve(200, UNAVAILABLE_JSON, 0), Duration.ofSeconds(2));

        assertThat(client.reserve(UUID.randomUUID(), "KB-100", 20).outcome())
                .isEqualTo(ReservationOutcome.UNAVAILABLE);
    }

    @Test
    void reserve_mapsUnknownSku() throws Exception {
        InventoryClient client = clientFor(serve(404, errorJson(404, "SKU_NOT_FOUND"), 0), Duration.ofSeconds(2));

        assertThat(client.reserve(UUID.randomUUID(), "NOPE-1", 1).outcome())
                .isEqualTo(ReservationOutcome.SKU_NOT_FOUND);
    }

    @Test
    void getReservation_sendsGet_andMapsReservationNotFound() throws Exception {
        UUID orderId = UUID.randomUUID();
        InventoryClient client = clientFor(serve(404, errorJson(404, "RESERVATION_NOT_FOUND"), 0), Duration.ofSeconds(2));

        ReservationResult result = client.getReservation(orderId);

        assertThat(result.outcome()).isEqualTo(ReservationOutcome.RESERVATION_NOT_FOUND);
        assertThat(seenMethod.get()).isEqualTo("GET");
        assertThat(seenPath.get()).isEqualTo("/internal/reservations/" + orderId);
    }

    @Test
    void getReservation_mapsReserved() throws Exception {
        InventoryClient client = clientFor(serve(200, RESERVED_JSON, 0), Duration.ofSeconds(2));

        assertThat(client.getReservation(UUID.randomUUID()).outcome()).isEqualTo(ReservationOutcome.RESERVED);
    }

    @Test
    void serverError_isUnknown_andNotRetried() throws Exception {
        InventoryClient client = clientFor(serve(500, errorJson(500, "INTERNAL_ERROR"), 0), Duration.ofSeconds(2));

        assertThat(client.reserve(UUID.randomUUID(), "KB-100", 1).outcome()).isEqualTo(ReservationOutcome.UNKNOWN);
        assertThat(hits.get()).isEqualTo(1);
    }

    @Test
    void conflict_isUnknown() throws Exception {
        InventoryClient client = clientFor(serve(409, errorJson(409, "IDEMPOTENCY_CONFLICT"), 0), Duration.ofSeconds(2));

        assertThat(client.reserve(UUID.randomUUID(), "KB-100", 1).outcome()).isEqualTo(ReservationOutcome.UNKNOWN);
    }

    @Test
    void slowInventory_timesOutQuickly_isUnknown_andNotRetried() throws Exception {
        // Inventory answers after 1.5 seconds but we only wait 300 ms.
        InventoryClient client = clientFor(serve(200, RESERVED_JSON, 1500), Duration.ofMillis(300));

        long start = System.nanoTime();
        ReservationResult result = client.reserve(UUID.randomUUID(), "SLOW-100", 1);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertThat(result.outcome()).isEqualTo(ReservationOutcome.UNKNOWN);
        assertThat(elapsedMs).isLessThan(1200);
        assertThat(hits.get()).isEqualTo(1); // a timeout is never retried
    }

    @Test
    void inventoryDown_isUnknown_afterThreeTries_withDelayBetween() throws Exception {
        int closedPort = closedPort();
        InventoryClient client = clientFor(closedPort, Duration.ofSeconds(2));

        long start = System.nanoTime();
        ReservationResult result = client.reserve(UUID.randomUUID(), "KB-100", 1);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertThat(result.outcome()).isEqualTo(ReservationOutcome.UNKNOWN);
        // 3 tries means 2 pauses of 200 ms each.
        assertThat(elapsedMs).isGreaterThanOrEqualTo(400);
    }

    @Test
    void inventoryDown_getReservation_isUnknown() throws Exception {
        InventoryClient client = clientFor(closedPort(), Duration.ofSeconds(2));

        assertThat(client.getReservation(UUID.randomUUID()).outcome()).isEqualTo(ReservationOutcome.UNKNOWN);
    }

    // ---- helpers ----

    private InventoryClient clientFor(int port, Duration readTimeout) {
        InventoryClientProperties properties = new InventoryClientProperties(
                "http://127.0.0.1:" + port, Duration.ofMillis(500), readTimeout, 3, Duration.ofMillis(200));
        RestClient restClient = new InventoryClientConfig().inventoryRestClient(RestClient.builder(), properties);
        return new InventoryClientImpl(restClient, properties);
    }

    private int closedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    /** Starts a fake Inventory that answers every request with the given status and JSON. Returns its port. */
    private int serve(int status, String json, long delayMs) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            seenMethod.set(exchange.getRequestMethod());
            seenPath.set(exchange.getRequestURI().getPath());
            seenBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                if (delayMs > 0) {
                    Thread.sleep(delayMs);
                }
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } catch (Exception ignored) {
                // the client may have given up already (timeout test)
            } finally {
                exchange.close();
            }
        });
        server.start();
        return server.getAddress().getPort();
    }

    private static String reservationJson(String status) {
        return "{\"orderId\":\"" + UUID.randomUUID() + "\",\"sku\":\"KB-100\",\"quantity\":2,"
                + "\"status\":\"" + status + "\",\"createdAt\":\"2026-12-10T10:00:00Z\"}";
    }

    private static String errorJson(int status, String code) {
        return "{\"timestamp\":\"2026-12-10T10:00:00Z\",\"status\":" + status + ",\"code\":\"" + code
                + "\",\"message\":\"test\",\"path\":\"/internal/reservations/x\",\"correlationId\":\"c-1\"}";
    }
}