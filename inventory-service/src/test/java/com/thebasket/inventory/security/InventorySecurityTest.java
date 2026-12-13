package com.thebasket.inventory.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;






/**
 * Checks who may call which Inventory endpoint, with the real filter chain and simulated tokens. To avoid
 * changing stock, the allowed calls use an unknown SKU or order: getting 404 (not 401/403) proves the security
 * check passed and the request reached the application.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
class InventorySecurityTest {

    private static final String RESERVE_BODY = "{\"sku\":\"NOPE-1\",\"quantity\":1}";
    private static final String REPLENISH_BODY = "{\"quantity\":5}";

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static RequestPostProcessor role(String role) {
        return jwt().jwt(token -> token.subject("someone")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    // ---- no token ----

    @Test
    void noToken_stockLookup_is401() throws Exception {
        mvc().perform(get("/api/inventory/KB-100"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void noToken_reservation_is401() throws Exception {
        mvc().perform(put("/internal/reservations/" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content(RESERVE_BODY))
                .andExpect(status().isUnauthorized());
    }

    // ---- /internal/** is for Order Service only ----

    @Test
    void customerToken_cannotReserveStock() throws Exception {
        mvc().perform(put("/internal/reservations/" + UUID.randomUUID()).with(role("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(RESERVE_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void staffToken_cannotReadReservations() throws Exception {
        mvc().perform(get("/internal/reservations/" + UUID.randomUUID()).with(role("OPERATIONS")))
                .andExpect(status().isForbidden());
    }

    @Test
    void serviceToken_canReachReservations() throws Exception {
        mvc().perform(get("/internal/reservations/" + UUID.randomUUID()).with(role("ORDER_SERVICE")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
    }

    // ---- /api/inventory ----

    @Test
    void anySignedInPerson_canLookAtStock() throws Exception {
        for (String role : new String[] {"CUSTOMER", "WAREHOUSE", "OPERATIONS"}) {
            mvc().perform(get("/api/inventory/NOPE-1").with(role(role)))
                    .andExpect(status().isNotFound()); // passed security, SKU just does not exist
        }
    }

    @Test
    void serviceToken_cannotUseThePeopleApi() throws Exception {
        mvc().perform(get("/api/inventory/KB-100").with(role("ORDER_SERVICE")))
                .andExpect(status().isForbidden());
    }

    @Test
    void customer_cannotAddStock() throws Exception {
        mvc().perform(post("/api/inventory/KB-100/replenishments").with(role("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(REPLENISH_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void warehouseAndOperations_mayAddStock() throws Exception {
        for (String role : new String[] {"WAREHOUSE", "OPERATIONS"}) {
            mvc().perform(post("/api/inventory/NOPE-1/replenishments").with(role(role))
                            .contentType(MediaType.APPLICATION_JSON).content(REPLENISH_BODY))
                    .andExpect(status().isNotFound()); // passed security, SKU does not exist: nothing changed
        }
    }

    @Test
    void unlistedPath_isDenied() throws Exception {
        mvc().perform(get("/api/unknown").with(role("OPERATIONS"))).andExpect(status().isForbidden());
    }
}
