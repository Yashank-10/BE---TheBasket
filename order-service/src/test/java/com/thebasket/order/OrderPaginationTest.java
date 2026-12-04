package com.thebasket.order;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;

class OrderPaginationTest extends AbstractOrderApiTest {

    // Fixed ids so the "same time, bigger id first" rule can be checked exactly.
    private static final String NEWEST = "00000000-0000-0000-0000-000000000009";
    private static final String TIE_3 = "00000000-0000-0000-0000-000000000003";
    private static final String TIE_2 = "00000000-0000-0000-0000-000000000002";
    private static final String TIE_1 = "00000000-0000-0000-0000-000000000001";
    private static final String OLDEST = "00000000-0000-0000-0000-000000000008";

    /** Inserts 5 orders directly: 1 newest, 3 with exactly the same time, 1 oldest. */
    private String customerWithFiveOrders() {
        String customer = newCustomer();
        Instant base = Instant.now().truncatedTo(ChronoUnit.MILLIS).minus(1, ChronoUnit.DAYS);
        insert(TIE_1, customer, base);
        insert(TIE_2, customer, base);
        insert(TIE_3, customer, base);
        insert(NEWEST, customer, base.plus(1, ChronoUnit.HOURS));
        insert(OLDEST, customer, base.minus(1, ChronoUnit.HOURS));
        return customer;
    }

    private void insert(String id, String customer, Instant createdAt) {
        // The fixed ids are the same for every test run, so remove leftovers of a crashed run first.
        jdbc.update("DELETE FROM customer_orders WHERE id = ?::uuid AND customer_id LIKE 'test-%'", id);
        jdbc.update("INSERT INTO customer_orders (id, customer_id, sku, quantity, status, created_at, updated_at) "
                        + "VALUES (?::uuid, ?, 'KB-100', 1, 'PENDING_RESERVATION', ?, ?)",
                id, customer, Timestamp.from(createdAt), Timestamp.from(createdAt));
    }

    @Test
    void newestFirstThenIdDescending() throws Exception {
        String customer = customerWithFiveOrders();

        mockMvc.perform(get("/api/orders").header(CUSTOMER_HEADER, customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.content", hasSize(5)))
                .andExpect(jsonPath("$.content[0].id").value(NEWEST))
                .andExpect(jsonPath("$.content[1].id").value(TIE_3))
                .andExpect(jsonPath("$.content[2].id").value(TIE_2))
                .andExpect(jsonPath("$.content[3].id").value(TIE_1))
                .andExpect(jsonPath("$.content[4].id").value(OLDEST));
    }

    @Test
    void pagesStartAtZeroAndKeepTheOrder() throws Exception {
        String customer = customerWithFiveOrders();

        mockMvc.perform(get("/api/orders?page=0&size=2").header(CUSTOMER_HEADER, customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].id").value(NEWEST))
                .andExpect(jsonPath("$.content[1].id").value(TIE_3));

        mockMvc.perform(get("/api/orders?page=1&size=2").header(CUSTOMER_HEADER, customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].id").value(TIE_2))
                .andExpect(jsonPath("$.content[1].id").value(TIE_1));

        mockMvc.perform(get("/api/orders?page=2&size=2").header(CUSTOMER_HEADER, customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(OLDEST));

        mockMvc.perform(get("/api/orders?page=3&size=2").header(CUSTOMER_HEADER, customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void sizeOneAndSizeHundredAreAccepted() throws Exception {
        String customer = newCustomer();
        mockMvc.perform(get("/api/orders?size=1").header(CUSTOMER_HEADER, customer)).andExpect(status().isOk());
        mockMvc.perform(get("/api/orders?size=100").header(CUSTOMER_HEADER, customer)).andExpect(status().isOk());
    }

    @Test
    void badPageOrSizeGives400() throws Exception {
        String customer = newCustomer();
        String[] badQueries = { "size=0", "size=101", "size=-1", "page=-1", "size=abc", "page=abc" };
        for (String query : badQueries) {
            mockMvc.perform(get("/api/orders?" + query).header(CUSTOMER_HEADER, customer))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.path").value("/api/orders"));
        }
    }

    @Test
    void listWithoutCustomerHeaderGives400() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_HEADER"));
    }
}
