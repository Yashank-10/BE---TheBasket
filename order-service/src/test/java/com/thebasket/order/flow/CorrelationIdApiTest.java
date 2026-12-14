package com.thebasket.order.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.thebasket.order.config.CorrelationIdFilter;

@SpringBootTest(properties = "eureka.client.enabled=false")
class CorrelationIdApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CorrelationIdFilter filter;

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).addFilter(filter).apply(springSecurity()).build();
    }

    /** A logged-in shopper: the customer id is the token's "sub" claim and the role is CUSTOMER. */
    private static RequestPostProcessor customer(String customerId) {
        return jwt().jwt(token -> token.subject(customerId)).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    @Test
    void requestWithoutHeader_getsNewId_inResponse() throws Exception {
        String id = mvc().perform(get("/api/orders/" + UUID.randomUUID()).with(customer("trace-a")))
                .andExpect(header().exists(CorrelationIdFilter.HEADER))
                .andReturn().getResponse().getHeader(CorrelationIdFilter.HEADER);

        assertThat(id).isNotBlank();
        assertThat(UUID.fromString(id)).isNotNull();
    }

    @Test
    void safeIncomingId_isKept_andEchoedInErrorBody() throws Exception {
        mvc().perform(get("/api/orders/" + UUID.randomUUID())
                        .with(customer("trace-b"))
                        .header("X-Correlation-Id", "trace-42"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(CorrelationIdFilter.HEADER, "trace-42"))
                .andExpect(jsonPath("$.correlationId").value("trace-42"));
    }

    @Test
    void unsafeIncomingId_isReplaced() throws Exception {
        String bad = "evil id with spaces\nand a newline";
        String id = mvc().perform(get("/api/orders/" + UUID.randomUUID())
                        .with(customer("trace-c"))
                        .header("X-Correlation-Id", bad))
                .andReturn().getResponse().getHeader(CorrelationIdFilter.HEADER);

        assertThat(id).isNotEqualTo(bad);
        assertThat(id).matches("[A-Za-z0-9._-]{1,100}");
    }

    @Test
    void tooLongIncomingId_isReplaced() throws Exception {
        String tooLong = "x".repeat(101);
        String id = mvc().perform(get("/api/orders/" + UUID.randomUUID())
                        .with(customer("trace-d"))
                        .header("X-Correlation-Id", tooLong))
                .andReturn().getResponse().getHeader(CorrelationIdFilter.HEADER);

        assertThat(id).isNotEqualTo(tooLong);
    }
}