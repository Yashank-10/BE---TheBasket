package com.thebasket.order.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.thebasket.order.client.InventoryClient;
import com.thebasket.order.client.ReservationOutcome;
import com.thebasket.order.client.ReservationResult;
import com.thebasket.order.entity.OrderStatusHistory;
import com.thebasket.order.repository.OrderStatusHistoryRepository;

/** Places an order through the API while Inventory is replaced by a mock, so each outcome is predictable. */
@SpringBootTest(properties = "eureka.client.enabled=false")
class OrderInventoryFlowTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private OrderStatusHistoryRepository historyRepository;

    @MockitoBean
    private InventoryClient inventoryClient;

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    /** A logged-in shopper: the customer id is the token's "sub" claim and the role is CUSTOMER. */
    private static RequestPostProcessor customer(String customerId) {
        return jwt().jwt(token -> token.subject(customerId)).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    private String place(String customerId, String sku, int quantity) throws Exception {
        return mvc().perform(post("/api/orders")
                        .with(customer(customerId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"" + sku + "\",\"quantity\":" + quantity + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private List<OrderStatusHistory> history(String responseJson) {
        UUID id = UUID.fromString(responseJson.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1"));
        return historyRepository.findByOrderIdOrderByIdAsc(id);
    }

    @Test
    void reserved_becomesConfirmed_withTwoHistoryRows() throws Exception {
        when(inventoryClient.reserve(any(), eq("KB-100"), eq(2)))
                .thenReturn(ReservationResult.of(ReservationOutcome.RESERVED));

        String body = place("flow-" + UUID.randomUUID(), "KB-100", 2);

        assertThat(body).contains("\"status\":\"CONFIRMED\"");
        List<OrderStatusHistory> rows = history(body);
        assertThat(rows).hasSize(2);
        assertThat(rows.get(1).getFromStatus().name()).isEqualTo("PENDING_RESERVATION");
        assertThat(rows.get(1).getToStatus().name()).isEqualTo("CONFIRMED");
        assertThat(rows.get(1).getReason()).isEqualTo("Stock reserved");
    }

    @Test
    void unavailable_becomesRejected_notEnoughStock() throws Exception {
        when(inventoryClient.reserve(any(), eq("KB-100"), eq(20)))
                .thenReturn(ReservationResult.of(ReservationOutcome.UNAVAILABLE));

        String body = place("flow-" + UUID.randomUUID(), "KB-100", 20);

        assertThat(body).contains("\"status\":\"REJECTED\"");
        assertThat(history(body).get(1).getReason()).isEqualTo("Not enough stock");
    }

    @Test
    void unknownSku_becomesRejected() throws Exception {
        when(inventoryClient.reserve(any(), eq("NOPE-1"), eq(1)))
                .thenReturn(ReservationResult.of(ReservationOutcome.SKU_NOT_FOUND));

        String body = place("flow-" + UUID.randomUUID(), "NOPE-1", 1);

        assertThat(body).contains("\"status\":\"REJECTED\"");
        assertThat(history(body).get(1).getReason()).isEqualTo("Unknown SKU");
    }

    @Test
    void inventoryUnknown_staysPending_andHistoryHasOneRow() throws Exception {
        when(inventoryClient.reserve(any(), eq("SLOW-100"), eq(1)))
                .thenReturn(ReservationResult.unknown("SocketTimeoutException"));

        String body = place("flow-" + UUID.randomUUID(), "SLOW-100", 1);

        assertThat(body).contains("\"status\":\"PENDING_RESERVATION\"");
        assertThat(history(body)).hasSize(1);
    }
}