package com.thebasket.order;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.jayway.jsonpath.JsonPath;

class OrderOwnershipTest extends AbstractOrderApiTest {

    private String createOrder(String customer) throws Exception {
        String json = mockMvc.perform(post("/api/orders")
                        .header(CUSTOMER_HEADER, customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"KB-100\",\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    @Test
    void ownerCanReadOrder() throws Exception {
        String owner = newCustomer();
        String id = createOrder(owner);

        mockMvc.perform(get("/api/orders/" + id).header(CUSTOMER_HEADER, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.sku").value("KB-100"))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.status").value("PENDING_RESERVATION"));
    }

    @Test
    void otherCustomerGets404() throws Exception {
        String id = createOrder(newCustomer());

        mockMvc.perform(get("/api/orders/" + id).header(CUSTOMER_HEADER, newCustomer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void unknownIdGives404() throws Exception {
        mockMvc.perform(get("/api/orders/" + UUID.randomUUID()).header(CUSTOMER_HEADER, newCustomer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void idThatIsNotAUuidGives400() throws Exception {
        mockMvc.perform(get("/api/orders/not-a-uuid").header(CUSTOMER_HEADER, newCustomer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
    }

    @Test
    void getWithoutCustomerHeaderGives400() throws Exception {
        mockMvc.perform(get("/api/orders/" + UUID.randomUUID()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_HEADER"));
    }

    @Test
    void listShowsOnlyMyOrders() throws Exception {
        String me = newCustomer();
        String other = newCustomer();
        String mine = createOrder(me);
        createOrder(other);

        mockMvc.perform(get("/api/orders").header(CUSTOMER_HEADER, me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(mine));
    }

    @Test
    void customerWithNoOrdersGetsEmptyPage() throws Exception {
        mockMvc.perform(get("/api/orders").header(CUSTOMER_HEADER, newCustomer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }
}
