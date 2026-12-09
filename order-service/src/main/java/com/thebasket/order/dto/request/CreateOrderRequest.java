package com.thebasket.order.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Body of POST /api/orders. The customer is NOT here: it comes from the request header.
public record CreateOrderRequest(
        @NotBlank(message = "sku is required")
        @Size(max = 50, message = "sku must be at most 50 characters")
        @Pattern(regexp = "[A-Z0-9-]*", message = "sku may contain only uppercase letters, digits and hyphen")
        String sku,

        @NotNull(message = "quantity is required")
        @Min(value = 1, message = "quantity must be between 1 and 20")
        @Max(value = 20, message = "quantity must be between 1 and 20")
        Integer quantity) {
}