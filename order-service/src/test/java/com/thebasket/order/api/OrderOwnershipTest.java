package com.thebasket.order.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.thebasket.order.client.InventoryClient;
import com.thebasket.order.client.ReservationResult;

@SpringBootTest(properties = {"eureka.client.enabled=false", "order.recovery.enabled=false"})
class OrderOwnershipTest {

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

    private static RequestPostProcessor customer(String subject) {
        return jwt().jwt(t -> t.subject(subject))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    @Test
    void customerCannotReadAnotherCustomersOrder() throws Exception {
        String customerA = "customer-a-" + UUID.randomUUID();
        String customerB = "customer-b-" + UUID.randomUUID();

        MvcResult created = mvc.perform(post("/api/orders")
                        .with(customer(customerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"KB-100\",\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andReturn();

        String response = created.getResponse().getContentAsString();
        String id = response.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mvc.perform(get("/api/orders/" + id).with(customer(customerB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));

        mvc.perform(get("/api/orders/" + id).with(customer(customerA)))
                .andExpect(status().isOk());
    }
}
