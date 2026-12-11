package com.thebasket.order.config;

import java.net.http.HttpClient;

import org.slf4j.MDC;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(InventoryClientProperties.class)
public class InventoryClientConfig {

    /** HTTP client for Inventory: connect timeout, read timeout, and the correlation id forwarded on every call. */
    @Bean
    public RestClient inventoryRestClient(InventoryClientProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        return RestClient.builder().baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .requestInterceptor(forwardCorrelationId())
                .build();
    }

    /** Copies the current request's correlation id into the X-Correlation-Id header of the call to Inventory. */
    private static ClientHttpRequestInterceptor forwardCorrelationId() {
        return (request, body, execution) -> {
            String id = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (id != null) {
                request.getHeaders().set(CorrelationIdFilter.HEADER, id);
            }
            return execution.execute(request, body);
        };
    }
}