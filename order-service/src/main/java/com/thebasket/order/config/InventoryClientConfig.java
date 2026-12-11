package com.thebasket.order.config;

import java.net.http.HttpClient;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;


@Configuration
@EnableConfigurationProperties(InventoryClientProperties.class)
public class InventoryClientConfig {

    /** HTTP client for Inventory with a connect timeout (default 1s) and a read timeout (default 3s). */
    @Bean
    public RestClient.Builder inventoryRestClientBuilder() {
        return RestClient.builder();
    }

    @Bean
    public RestClient inventoryRestClient(RestClient.Builder builder, InventoryClientProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        return builder.baseUrl(properties.baseUrl()).requestFactory(requestFactory).build();
    }
}