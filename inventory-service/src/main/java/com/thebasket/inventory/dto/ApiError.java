package com.thebasket.inventory.dto;

import java.time.Instant;

/** Common error shape agreed by the whole team. */
public record ApiError(Instant timestamp, int status, String code, String message, String path, String correlationId) {
}
