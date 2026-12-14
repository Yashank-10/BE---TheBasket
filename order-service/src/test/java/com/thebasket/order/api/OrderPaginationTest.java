package com.thebasket.order.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.thebasket.order.client.InventoryClient;
import com.thebasket.order.client.ReservationResult;

@SpringBootTest(properties = {"eureka.client.enabled=false", "order.recovery.enabled=false"})
class OrderPaginationTest {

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
    void sizeZeroReturns400() throws Exception {
        mvc.perform(get("/api/orders").with(customer()).param("size", "0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void size101Returns400() throws Exception {
        mvc.perform(get("/api/orders").with(customer()).param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pageMinusOneReturns400() throws Exception {
        mvc.perform(get("/api/orders").with(customer()).param("page", "-1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void size100Returns200() throws Exception {
        mvc.perform(get("/api/orders").with(customer()).param("size", "100"))
                .andExpect(status().isOk());
    }
}
