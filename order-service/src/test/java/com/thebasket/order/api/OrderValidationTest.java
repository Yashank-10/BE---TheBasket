package com.thebasket.order.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.thebasket.order.client.InventoryClient;
import com.thebasket.order.client.ReservationResult;

@SpringBootTest(properties = {"eureka.client.enabled=false", "order.recovery.enabled=false"})
class OrderValidationTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private InventoryClient inventoryClient;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(inventoryClient.reserve(any(), any(), anyInt()))
                .thenReturn(ReservationResult.unknown("test"));
    }

    private static RequestPostProcessor customer() {
        return jwt().jwt(t -> t.subject(UUID.randomUUID().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    @Test
    void validPostReturns201() throws Exception {
        mvc.perform(post("/api/orders")
                        .with(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"KB-100\",\"quantity\":1}"))
                .andExpect(status().isCreated());
    }

    @Test
    void lowercaseSkuReturns400() throws Exception {
        postBad("{\"sku\":\"kb-100\",\"quantity\":1}");
    }

    @Test
    void underscoreSkuReturns400() throws Exception {
        postBad("{\"sku\":\"KB_100\",\"quantity\":1}");
    }

    @Test
    void missingSkuReturns400() throws Exception {
        postBad("{\"quantity\":1}");
    }

    @Test
    void quantityZeroReturns400() throws Exception {
        postBad("{\"sku\":\"KB-100\",\"quantity\":0}");
    }

    @Test
    void quantityTwentyOneReturns400() throws Exception {
        postBad("{\"sku\":\"KB-100\",\"quantity\":21}");
    }

    @Test
    void nonJsonBodyReturns400() throws Exception {
        mvc.perform(post("/api/orders")
                        .with(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("not-json"))
                .andExpect(status().isBadRequest());
    }

    private void postBad(String body) throws Exception {
        mvc.perform(post("/api/orders")
                        .with(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }
}
