package com.thebasket.order.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings under inventory.client in application.yml. */
@ConfigurationProperties(prefix = "inventory.client")
public record InventoryClientProperties(
        @DefaultValue("http://localhost:8082") String baseUrl,
        @DefaultValue("1s") Duration connectTimeout,
        @DefaultValue("3s") Duration readTimeout) {
}