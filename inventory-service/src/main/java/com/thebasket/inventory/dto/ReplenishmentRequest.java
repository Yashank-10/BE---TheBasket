package com.thebasket.inventory.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ReplenishmentRequest(
        @NotNull(message = "quantity is required")
        @Min(value = 1, message = "quantity must be between 1 and 10000")
        @Max(value = 10000, message = "quantity must be between 1 and 10000")
        Integer quantity) {
}
