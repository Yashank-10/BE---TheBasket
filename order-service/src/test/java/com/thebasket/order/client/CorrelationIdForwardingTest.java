package com.thebasket.order.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;
import com.thebasket.order.client.impl.InventoryClientImpl;
import com.thebasket.order.config.CorrelationIdFilter;
import com.thebasket.order.config.InventoryClientConfig;
import com.thebasket.order.config.InventoryClientProperties;

/** Checks that the correlation id of the current request reaches Inventory in the X-Correlation-Id header. */
class CorrelationIdForwardingTest {

    @Test
    void reserve_forwardsCorrelationIdToInventory() throws Exception {
        AtomicReference<String> seen = new AtomicReference<>();
        String json = "{\"orderId\":\"" + UUID.randomUUID() + "\",\"sku\":\"KB-100\",\"quantity\":1,"
                + "\"status\":\"RESERVED\",\"createdAt\":\"2026-12-10T10:00:00Z\"}";

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            seen.set(exchange.getRequestHeaders().getFirst(CorrelationIdFilter.HEADER));
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            InventoryClientProperties properties = new InventoryClientProperties(
                    "http://127.0.0.1:" + server.getAddress().getPort(),
                    Duration.ofMillis(500), Duration.ofSeconds(2), 3, Duration.ofMillis(10));
            RestClient restClient = new InventoryClientConfig().inventoryRestClient(RestClient.builder(), properties);
            InventoryClient client = new InventoryClientImpl(restClient);

            MDC.put(CorrelationIdFilter.MDC_KEY, "order-trace-7");
            try {
                client.reserve(UUID.randomUUID(), "KB-100", 1);
            } finally {
                MDC.remove(CorrelationIdFilter.MDC_KEY);
            }

            assertThat(seen.get()).isEqualTo("order-trace-7");
        } finally {
            server.stop(0);
        }
    }
}