package com.thebasket.order.config;

import java.net.http.HttpClient;

import org.slf4j.MDC;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.thebasket.order.security.ServiceTokenProvider;

@Configuration
@EnableConfigurationProperties(InventoryClientProperties.class)
public class InventoryClientConfig {

    /**
     * HTTP client for Inventory: connect timeout, read timeout, the correlation id forwarded on every call, and
     * the service access token (Authorization: Bearer ...) that Inventory requires on /internal/**.
     */
    @Bean
    public RestClient inventoryRestClient(InventoryClientProperties properties, ServiceTokenProvider tokens) {
        return builder(properties)
                .requestInterceptor(attachServiceToken(tokens))
                .build();
    }

    /** Same client without a token. Used by unit tests that talk to a fake Inventory. */
    public RestClient inventoryRestClient(InventoryClientProperties properties) {
        return builder(properties).build();
    }

    private RestClient.Builder builder(InventoryClientProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        return RestClient.builder().baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .requestInterceptor(forwardCorrelationId());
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

    /**
     * Adds "Authorization: Bearer <service token>" to every call to Inventory. The token belongs to Order Service
     * itself, not to the shopper, so it also works for the background recovery job. If no token can be obtained
     * the call fails like any other network problem and the order simply stays PENDING_RESERVATION for recovery.
     */
    private static ClientHttpRequestInterceptor attachServiceToken(ServiceTokenProvider tokens) {
        return (request, body, execution) -> {
            request.getHeaders().set(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.token());
            return execution.execute(request, body);
        };
    }
}
