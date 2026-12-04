package com.thebasket.order;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Base class for the API tests.
 *
 * - Uses the REAL PostgreSQL (order_db on port 5433, from application.yml). No H2.
 *   Start it first with: docker compose up -d
 * - Eureka is switched off, so the tests do not need the Discovery Server.
 * - Every test uses its own random customer ids and removes its own rows afterwards,
 *   so the tests do not touch orders you created by hand.
 */
@SpringBootTest(properties = { "eureka.client.enabled=false", "spring.cloud.discovery.enabled=false" })
abstract class AbstractOrderApiTest {

    static final String CUSTOMER_HEADER = "X-Customer-Id";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    protected JdbcTemplate jdbc;

    protected MockMvc mockMvc;

    private final List<String> customerIds = new ArrayList<>();

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @AfterEach
    void deleteTestData() {
        for (String customerId : customerIds) {
            jdbc.update("DELETE FROM order_status_history WHERE order_id IN "
                    + "(SELECT id FROM customer_orders WHERE customer_id = ?)", customerId);
            jdbc.update("DELETE FROM customer_orders WHERE customer_id = ?", customerId);
        }
    }

    /** A new customer id that nobody else uses. */
    protected String newCustomer() {
        String customerId = "test-" + UUID.randomUUID();
        customerIds.add(customerId);
        return customerId;
    }
}
