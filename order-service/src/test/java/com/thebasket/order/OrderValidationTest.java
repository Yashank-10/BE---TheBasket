package com.thebasket.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;

class OrderValidationTest extends AbstractOrderApiTest {

    @Test
    void validOrderIsCreatedWithLocationAndOneHistoryRow() throws Exception {
        String customer = newCustomer();

        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header(CUSTOMER_HEADER, customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"KB-100\",\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.sku").value("KB-100"))
                .andExpect(jsonPath("$.quantity").value(1))
                .andExpect(jsonPath("$.status").value("PENDING_RESERVATION"))
                .andExpect(jsonPath("$.createdAt", notNullValue()))
                .andReturn();

        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        assertThat(result.getResponse().getHeader("Location")).isEqualTo("/api/orders/" + id);

        Integer historyRows = jdbc.queryForObject(
                "SELECT count(*) FROM order_status_history WHERE order_id = ?::uuid AND from_status IS NULL "
                        + "AND to_status = 'PENDING_RESERVATION'", Integer.class, id);
        assertThat(historyRows).isEqualTo(1);
    }

    @Test
    void quantityTwentyIsAccepted() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .header(CUSTOMER_HEADER, newCustomer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"A\",\"quantity\":20}"))
                .andExpect(status().isCreated());
    }

    @Test
    void badInputGives400WithCommonErrorJson() throws Exception {
        String[] badBodies = {
                "{\"sku\":\"kb-100\",\"quantity\":1}",       // lowercase
                "{\"sku\":\"KB 100\",\"quantity\":1}",       // space
                "{\"sku\":\"KB_100\",\"quantity\":1}",       // underscore
                "{\"sku\":\"\",\"quantity\":1}",             // empty
                "{\"sku\":\"   \",\"quantity\":1}",          // blank
                "{\"quantity\":1}",                          // sku missing
                "{\"sku\":\"KB-100\",\"quantity\":0}",       // too small
                "{\"sku\":\"KB-100\",\"quantity\":21}",      // too big
                "{\"sku\":\"KB-100\",\"quantity\":-5}",      // negative
                "{\"sku\":\"KB-100\"}",                      // quantity missing
                "{\"sku\":\"" + "A".repeat(51) + "\",\"quantity\":1}" // sku too long
        };
        for (String body : badBodies) {
            mockMvc.perform(post("/api/orders")
                            .header(CUSTOMER_HEADER, newCustomer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.message", notNullValue()))
                    .andExpect(jsonPath("$.path").value("/api/orders"))
                    .andExpect(jsonPath("$.timestamp", notNullValue()))
                    .andExpect(jsonPath("$.correlationId", notNullValue()));
        }
    }

    @Test
    void notJsonGives400() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .header(CUSTOMER_HEADER, newCustomer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("this is not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void quantityThatIsNotANumberGives400() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .header(CUSTOMER_HEADER, newCustomer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"KB-100\",\"quantity\":\"many\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void missingCustomerHeaderGives400() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"KB-100\",\"quantity\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_HEADER"));
    }

    @Test
    void blankCustomerHeaderGives400() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .header(CUSTOMER_HEADER, "   ")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"KB-100\",\"quantity\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void customerIdInTheBodyIsIgnored() throws Exception {
        String headerCustomer = newCustomer();
        String bodyCustomer = newCustomer();

        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header(CUSTOMER_HEADER, headerCustomer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"KB-100\",\"quantity\":1,\"customerId\":\"" + bodyCustomer + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();

        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        String owner = jdbc.queryForObject("SELECT customer_id FROM customer_orders WHERE id = ?::uuid", String.class, id);
        assertThat(owner).isEqualTo(headerCustomer);
    }
}
