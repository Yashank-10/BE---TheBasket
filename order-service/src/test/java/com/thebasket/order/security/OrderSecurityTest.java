package com.thebasket.order.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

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
import com.thebasket.order.client.ReservationOutcome;
import com.thebasket.order.client.ReservationResult;

/**
 * Checks the security rules of the Order API with the real filter chain. The token is simulated (no Keycloak
 * needed): what matters here is what the service does with a token that has a given subject and role.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
class OrderSecurityTest {

    private static final String BODY = "{\"sku\":\"KB-100\",\"quantity\":1}";

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private InventoryClient inventoryClient;

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static RequestPostProcessor tokenOf(String subject, String role) {
        return jwt().jwt(token -> token.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void noToken_gets401_inTheCommonErrorShape() throws Exception {
        mvc().perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.path").value("/api/orders"));
    }

    @Test
    void noToken_cannotCreateAnOrder() throws Exception {
        mvc().perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void warehouseStaff_getsForbidden403_onOrders() throws Exception {
        mvc().perform(get("/api/orders").with(tokenOf("staff-1", "WAREHOUSE")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void serviceToken_cannotUseTheCustomerApi() throws Exception {
        mvc().perform(get("/api/orders").with(tokenOf("svc", "ORDER_SERVICE")))
                .andExpect(status().isForbidden());
    }

    @Test
    void customer_canCreateOrder_andCustomerIdComesFromTheToken() throws Exception {
        when(inventoryClient.reserve(any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(ReservationResult.of(ReservationOutcome.RESERVED));

        mvc().perform(post("/api/orders")
                        .with(tokenOf(UUID.randomUUID().toString(), "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void aSpoofedXCustomerIdHeader_isIgnored() throws Exception {
        when(inventoryClient.reserve(any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(ReservationResult.of(ReservationOutcome.RESERVED));
        String alice = UUID.randomUUID().toString();
        String created = mvc().perform(post("/api/orders")
                        .with(tokenOf(alice, "CUSTOMER"))
                        .header("X-Customer-Id", "mallory")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = created.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        // The order belongs to the token's subject, so the real owner can read it...
        mvc().perform(get("/api/orders/" + id).with(tokenOf(alice, "CUSTOMER"))).andExpect(status().isOk());
        // ...and the name in the header owns nothing.
        mvc().perform(get("/api/orders/" + id).with(tokenOf("mallory", "CUSTOMER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void customer_cannotReadSomeoneElsesOrder() throws Exception {
        when(inventoryClient.reserve(any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(ReservationResult.of(ReservationOutcome.RESERVED));
        String alice = UUID.randomUUID().toString();
        String bob = UUID.randomUUID().toString();
        String created = mvc().perform(post("/api/orders").with(tokenOf(alice, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andReturn().getResponse().getContentAsString();
        String id = created.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mvc().perform(get("/api/orders/" + id).with(tokenOf(bob, "CUSTOMER")))
                .andExpect(status().isNotFound()); // 404, not 403: we do not even confirm the order exists
        mvc().perform(get("/api/orders").with(tokenOf(bob, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void unlistedPath_isDeniedEvenWithAValidCustomerToken() throws Exception {
        mvc().perform(get("/api/anything-else").with(tokenOf("c1", "CUSTOMER")))
                .andExpect(status().isForbidden());
    }
}
